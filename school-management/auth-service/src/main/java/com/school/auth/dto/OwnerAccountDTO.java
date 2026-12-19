package com.school.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A BUSINESS_OWNER account as shown to the Super Admin. Never carries the password. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerAccountDTO {
    private Long id;
    private String name;
    private String email;
    private String status;
}
