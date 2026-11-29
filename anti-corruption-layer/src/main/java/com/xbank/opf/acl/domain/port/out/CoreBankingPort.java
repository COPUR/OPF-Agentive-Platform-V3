package com.xbank.opf.acl.domain.port.out;

import com.xbank.opf.acl.domain.model.CoreBankingRequest;
import com.xbank.opf.acl.domain.model.CoreBankingResponse;

public interface CoreBankingPort {

    CoreBankingResponse execute(CoreBankingRequest request);
}
