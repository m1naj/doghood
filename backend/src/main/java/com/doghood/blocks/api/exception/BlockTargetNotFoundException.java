package com.doghood.blocks.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class BlockTargetNotFoundException extends ApiException {

    public BlockTargetNotFoundException() {
        super(HttpStatus.NOT_FOUND, "block_target_not_found", "Publication for blocking not found");
    }
}
