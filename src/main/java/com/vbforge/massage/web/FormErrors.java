package com.vbforge.massage.web;

import org.springframework.validation.BindingResult;

import java.util.HashMap;
import java.util.Map;

final class FormErrors {

    private FormErrors() {}

    static Map<String, String> of(BindingResult br) {
        Map<String, String> errors = new HashMap<>();
        br.getFieldErrors().forEach(e ->
                errors.putIfAbsent(e.getField(), e.isBindingFailure() ? "Invalid value" : e.getDefaultMessage()));
        return errors;
    }
}