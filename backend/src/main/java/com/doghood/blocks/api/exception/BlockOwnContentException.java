package com.doghood.blocks.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class BlockOwnContentException extends ApiException {

    public BlockOwnContentException() {
        super(HttpStatus.BAD_REQUEST, "block_own_content", "You cannot block yourself");
    }
}
