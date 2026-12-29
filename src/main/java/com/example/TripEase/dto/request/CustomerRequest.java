package com.example.TripEase.dto.request;

import com.example.TripEase.Enum.Gender;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class CustomerRequest {

    private String name;
    private Integer age;
    private String emailId;
    private Gender gender;
}
