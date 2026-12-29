package com.example.TripEase.dto.response;

import com.example.TripEase.Enum.TripStatus;
import lombok.*;


import java.util.Date;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class BookingResponse {
    private int bookingId;
    private String pickup;
    private String destination;
    private double tripDistanceInKm;
    private TripStatus tripStatus;
    private double billAmount;
    private Date bookedAt;
    private Date lastUpdateAt;

    CustomerResponse customerResponse;
    CabResponse cabResponse;
}
