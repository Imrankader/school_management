package com.school.auth.dto;

import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SchoolThemeDTO {

    /** A hex colour like #4f46e5; null clears the school's theme back to the default. */
    @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Theme colour must be a hex colour like #4f46e5")
    private String themeColor;
}
