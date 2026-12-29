package com.example.TripEase.service;


import com.example.TripEase.dto.request.DriverRequest;
import com.example.TripEase.dto.response.DriverResponse;
import com.example.TripEase.model.Driver;
import com.example.TripEase.repository.DriverRepository;
import com.example.TripEase.transformer.DriverTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DriverService {

    @Autowired
    DriverRepository driverRepository;


    public DriverResponse addDriver(DriverRequest driverRequest) {

        Driver driver = DriverTransformer.driverRequestToDriver(driverRequest);
        driverRepository.save(driver);

        return DriverTransformer.driverToDriverResponse(driver);
    }

    // NEW API support: fetch a driver profile with its assigned cab, when present.
    public DriverResponse getDriver(int driverId) {
        Driver driver = driverRepository.findById(driverId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Driver not found"));
        DriverResponse response = DriverTransformer.driverToDriverResponse(driver);
        if (driver.getCab() != null) {
            response.setCabResponse(com.example.TripEase.transformer.CabTransformer
                    .cabToCabResponse(driver.getCab(), driver));
        }
        return response;
    }
}
