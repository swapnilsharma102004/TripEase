package com.example.TripEase.dto.request;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class CabRequest {

    @NotBlank(message = "Cab number is required")
    private String cabNumber;
    @NotBlank(message = "Cab model is required")
    private String cabModel;
    @NotNull(message = "Per-kilometer rate is required")
    @Positive(message = "Per-kilometer rate must be greater than zero")
    private Double perKmRate;

}
