"""Executable Cucumber/Gherkin step definitions for OPF-112 visibility-based CI runner selection."""

from __future__ import annotations

import pathlib
import re
import sys
from dataclasses import dataclass, field
from typing import Any, Callable

ROOT = pathlib.Path(__file__).resolve().parents[2]
if str(ROOT / "scripts") not in sys.path:
    sys.path.insert(0, str(ROOT / "scripts"))

import test_workflow_runners as runner_policy  # noqa: E402

StepHandler = Callable[..., None]


@dataclass
class ScenarioContext:
    visibility: str | None = None
    repo_vars_cases: list[dict[str, str]] = field(default_factory=list)
    workflow_text: str = ""
    raw_runs_on_values: list[str] = field(default_factory=list)
    evaluated_results: list[Any] = field(default_factory=list)
    policy_errors: list[str] = field(default_factory=list)
    negative_rejections: list[tuple[str, list[str]]] = field(default_factory=list)


STEP_REGISTRY: list[tuple[str, re.Pattern[str], StepHandler]] = []


def _register(keyword: str, pattern: str) -> Callable[[StepHandler], StepHandler]:
    compiled = re.compile(pattern)

    def decorator(func: StepHandler) -> StepHandler:
        STEP_REGISTRY.append((keyword, compiled, func))
        return func

    return decorator


def given(pattern: str) -> Callable[[StepHandler], StepHandler]:
    return _register("Given", pattern)


def when(pattern: str) -> Callable[[StepHandler], StepHandler]:
    return _register("When", pattern)


def then(pattern: str) -> Callable[[StepHandler], StepHandler]:
    return _register("Then", pattern)


@given(r'^repository visibility is "public" with or without "CI_RUNNER_LABELS" set$')
def step_given_public_repo_with_or_without_var(ctx: ScenarioContext) -> None:
    ctx.visibility = "public"
    ctx.repo_vars_cases = [
        {},
        {"CI_RUNNER_LABELS": '["self-hosted", "linux", "copur-free"]'},
        {"CI_RUNNER_LABELS": '["self-hosted", "linux", "custom-runner"]'},
    ]


@given(r'^repository visibility is "private"$')
def step_given_private_repo(ctx: ScenarioContext) -> None:
    ctx.visibility = "private"
    ctx.repo_vars_cases = [{}]


@given(r"^change-evidence\.yml and scripts/test_workflow_runners\.py are checked$")
def step_given_workflow_and_policy_checked(ctx: ScenarioContext) -> None:
    wf_path = ROOT / ".github" / "workflows" / "change-evidence.yml"
    test_path = ROOT / "scripts" / "test_workflow_runners.py"
    assert wf_path.is_file(), "Missing .github/workflows/change-evidence.yml"
    assert test_path.is_file(), "Missing scripts/test_workflow_runners.py"
    ctx.workflow_text = wf_path.read_text(encoding="utf-8")
    ctx.raw_runs_on_values = runner_policy.extract_runs_on_values(ctx.workflow_text)


@when(r"^GitHub Actions evaluates runs-on for change-evidence\.yml \(1 job\)$")
def step_when_evaluate_change_evidence_runs_on(ctx: ScenarioContext) -> None:
    wf_path = ROOT / ".github" / "workflows" / "change-evidence.yml"
    assert wf_path.is_file(), "Missing .github/workflows/change-evidence.yml"
    ctx.workflow_text = wf_path.read_text(encoding="utf-8")
    ctx.raw_runs_on_values = runner_policy.extract_runs_on_values(ctx.workflow_text)
    assert len(ctx.raw_runs_on_values) == 1, f"Expected 1 job in change-evidence.yml, found {len(ctx.raw_runs_on_values)}"
    is_private = ctx.visibility == "private"
    ctx.evaluated_results = [
        runner_policy.evaluate_runs_on(ctx.raw_runs_on_values[0], is_private=is_private, repo_vars=repo_vars)
        for repo_vars in ctx.repo_vars_cases
    ]


@when(r"^the runner policy and Cucumber suites run$")
def step_when_runner_policy_and_cucumber_run(ctx: ScenarioContext) -> None:
    ctx.policy_errors = []
    for raw_runs_on in ctx.raw_runs_on_values:
        ctx.policy_errors.extend(runner_policy.validate_runs_on_policy(raw_runs_on))

    paid_or_nonstandard = [
        "ubuntu-24.04-arm",
        "ubuntu-latest-4-cores",
        "macos-15-large",
        "windows-latest",
        '["self-hosted", "ubuntu-latest"]',
        "${{ fromJSON(vars.CI_RUNNER_LABELS || '[\"self-hosted\", \"linux\", \"copur-free\"]') }}",
    ]
    ctx.negative_rejections = [
        (candidate, runner_policy.validate_runs_on_policy(candidate)) for candidate in paid_or_nonstandard
    ]


@then(r'^runs-on resolves to "ubuntu-latest" unwrapped from any self-hosted list$')
def step_then_resolves_to_ubuntu_latest_unwrapped(ctx: ScenarioContext) -> None:
    assert ctx.evaluated_results, "No runs-on evaluations recorded"
    for resolved in ctx.evaluated_results:
        assert not isinstance(resolved, list), f"ubuntu-latest must not be wrapped in a list: {resolved!r}"
        assert resolved == "ubuntu-latest", f"Expected 'ubuntu-latest', got {resolved!r}"


@then(r"^zero listed jobs select a self-hosted or paid runner$")
def step_then_zero_public_self_hosted_or_paid(ctx: ScenarioContext) -> None:
    yml_files = sorted((ROOT / ".github" / "workflows").glob("*.yml"))
    assert yml_files, "Expected at least one workflow file"
    for wf in yml_files:
        for raw in runner_policy.extract_runs_on_values(wf.read_text(encoding="utf-8")):
            for repo_vars in ctx.repo_vars_cases:
                resolved = runner_policy.evaluate_runs_on(raw, is_private=False, repo_vars=repo_vars)
                assert resolved == "ubuntu-latest", f"{wf.name}: public job resolved to {resolved!r}"
                assert not isinstance(resolved, list), f"{wf.name}: public job wrapped in list {resolved!r}"


@then(r'^runs-on resolves to \["self-hosted", "linux", "copur-free"\]$')
def step_then_resolves_to_copur_free_list(ctx: ScenarioContext) -> None:
    assert ctx.evaluated_results, "No runs-on evaluations recorded"
    for resolved in ctx.evaluated_results:
        assert resolved == ["self-hosted", "linux", "copur-free"], (
            f"Expected ['self-hosted', 'linux', 'copur-free'], got {resolved!r}"
        )


@then(r"^repository variables and runner registrations stay unchanged$")
def step_then_no_var_edits_or_runner_registration(ctx: ScenarioContext) -> None:
    assert "vars.CI_RUNNER_LABELS" not in ctx.workflow_text, (
        "Workflow must not depend on mutable CI_RUNNER_LABELS repository variable"
    )
    assert "actions/runners/registration-token" not in ctx.workflow_text
    assert "gh variable set" not in ctx.workflow_text


@then(
    r"^paid/nonstandard runners fail and all triggers, gates, tests, checks, coverage, and security scans remain intact$"
)
def step_then_paid_rejected_and_gates_intact(ctx: ScenarioContext) -> None:
    assert ctx.policy_errors == [], f"Active workflow failed runner policy: {ctx.policy_errors}"
    for candidate, errors in ctx.negative_rejections:
        assert errors, f"Expected paid/nonstandard runner {candidate!r} to be rejected"
    for required_gate in (
        "pull_request:",
        "push:",
        "- master",
        "verify-change-evidence:",
        "actions/checkout@11d5960a326750d5838078e36cf38b85af677262",
        "scripts/test_verify_change_evidence.py",
        "scripts/test_compose_mongodb_lts.py",
        "scripts/test_portal_lockfile_sync.py",
        "scripts/test_workflow_runners.py",
        "scripts/verify_change_evidence.py",
    ):
        assert required_gate in ctx.workflow_text, f"Missing preserved trigger/gate: {required_gate}"
