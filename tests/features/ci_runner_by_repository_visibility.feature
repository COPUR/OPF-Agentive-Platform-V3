@OPF-112 @UC-OPF-03 @OPF-FS-03 @OPF-F11 @p0
Feature: Select free CI runner by repository visibility
  As the owner of OPF-Agentive-Platform-V3
  I want CI jobs to select runners by visibility
  So public runs use ubuntu-latest and private runs restore free self-hosted runners

  @p0 @public @happy
  Scenario: Public repo uses ubuntu-latest even if a runner variable is set
    Given repository visibility is "public" with or without "CI_RUNNER_LABELS" set
    When GitHub Actions evaluates runs-on for change-evidence.yml (1 job)
    Then runs-on resolves to "ubuntu-latest" unwrapped from any self-hosted list
    And zero listed jobs select a self-hosted or paid runner

  @p0 @private @happy
  Scenario: Private repo restores the free self-hosted runner
    Given repository visibility is "private"
    When GitHub Actions evaluates runs-on for change-evidence.yml (1 job)
    Then runs-on resolves to ["self-hosted", "linux", "copur-free"]
    And repository variables and runner registrations stay unchanged

  @p0 @gates @negative
  Scenario: Runner policy rejects paid runners and keeps all gates intact
    Given change-evidence.yml and scripts/test_workflow_runners.py are checked
    When the runner policy and Cucumber suites run
    Then paid/nonstandard runners fail and all triggers, gates, tests, checks, coverage, and security scans remain intact
