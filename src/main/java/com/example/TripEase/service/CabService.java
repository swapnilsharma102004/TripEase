package com.example.TripEase.service;

import com.example.TripEase.dto.request.CabRequest;
import com.example.TripEase.dto.response.CabResponse;
import com.example.TripEase.exception.DriverNotFoundException;
import com.example.TripEase.model.Cab;
import com.example.TripEase.model.Driver;
import com.example.TripEase.repository.DriverRepository;
import com.example.TripEase.transformer.CabTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class CabService {

    @Autowired
    DriverRepository driverRepository;


    public CabResponse registerCab(CabRequest cabRequest, int driverId) {

        Optional<Driver> optionalDriver = driverRepository.findById(driverId);
        if(optionalDriver.isEmpty()) {
            throw new DriverNotFoundException("Invalid Driver Id");
        }
        Driver driver = optionalDriver.get();
        Cab cab= CabTransformer.cabRequestToCab(cabRequest);
        driver.setCab(cab);

        Driver savedDriver=driverRepository.save(driver);//saves both driver and cab because of parent child relation
        return CabTransformer.cabToCabResponse(savedDriver.getCab(),savedDriver);
    }
}
