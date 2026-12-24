package com.doghood.blocks.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class BlockNotFoundException extends ApiException {

    public BlockNotFoundException() {
        super(HttpStatus.NOT_FOUND, "block_not_found", "Block not found");
    }
}
