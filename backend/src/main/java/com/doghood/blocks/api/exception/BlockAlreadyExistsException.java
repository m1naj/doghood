package com.doghood.blocks.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class BlockAlreadyExistsException extends ApiException {

    public BlockAlreadyExistsException() {
        super(HttpStatus.CONFLICT, "block_already_exists", "This author is already blocked");
    }
}
