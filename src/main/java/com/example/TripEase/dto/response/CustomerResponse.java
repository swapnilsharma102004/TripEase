package com.example.TripEase.dto.response;


import lombok.*;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class CustomerResponse {
    private Integer customerId;
    private String name;
    private Integer age;
    private String emailId;
}
