package com.tp.system.dto;

import java.util.Map;

public record LoginResult(String tokenName, String tokenValue, Map<String, Object> user) {
}
