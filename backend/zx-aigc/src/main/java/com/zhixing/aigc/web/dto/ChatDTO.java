package com.zhixing.aigc.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatDTO(
        @NotBlank(message = "问题不能为空")
        @Size(max = 2000, message = "问题过长")
        String question,
        @NotBlank(message = "会话不能为空")
        String sessionId,
        Integer agentId) {
}