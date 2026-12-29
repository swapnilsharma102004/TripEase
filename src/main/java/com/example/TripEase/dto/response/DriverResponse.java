package com.example.TripEase.dto.response;

import lombok.*;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class DriverResponse {
    private int driverId;
    private String name;
    private Integer age;
    private String emailId;
    private CabResponse cabResponse;
}
