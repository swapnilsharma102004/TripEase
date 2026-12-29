package com.example.TripEase.service;


import com.example.TripEase.dto.request.DriverRequest;
import com.example.TripEase.dto.response.DriverResponse;
import com.example.TripEase.model.Driver;
import com.example.TripEase.repository.DriverRepository;
import com.example.TripEase.transformer.DriverTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class DriverService {

    @Autowired
    DriverRepository driverRepository;


    public DriverResponse addDriver(DriverRequest driverRequest) {

        Driver driver = DriverTransformer.driverRequestToDriver(driverRequest);
        driverRepository.save(driver);

        return DriverTransformer.driverToDriverResponse(driver);
    }
}
