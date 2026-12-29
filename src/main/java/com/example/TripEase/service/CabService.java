package com.example.TripEase.service;

import com.example.TripEase.dto.request.CabRequest;
import com.example.TripEase.dto.response.CabResponse;
import com.example.TripEase.exception.DriverNotFoundException;
import com.example.TripEase.model.Cab;
import com.example.TripEase.model.Driver;
import com.example.TripEase.repository.DriverRepository;
import com.example.TripEase.repository.CabRepository;
import com.example.TripEase.transformer.CabTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.stream.Collectors;

import java.util.Optional;

@Service
public class CabService {

    @Autowired
    DriverRepository driverRepository;

    @Autowired
    CabRepository cabRepository;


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

    // NEW API support: show all cabs currently available for booking.
    public List<CabResponse> getAvailableCabs() {
        return cabRepository.findAllByAvailableTrue().stream()
                .map(cab -> CabTransformer.cabToCabResponse(cab, driverRepository.getDriverByCabId(cab.getCabId())))
                .collect(Collectors.toList());
    }

    // NEW API support: let a driver set their assigned cab online or offline.
    public CabResponse setCabAvailability(int cabId, boolean available) {
        Cab cab = cabRepository.findById(cabId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cab not found"));
        Driver driver = driverRepository.getDriverByCabId(cabId);
        if (driver == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Driver assigned to cab not found");
        }
        cab.setAvailable(available);
        cabRepository.save(cab);
        return CabTransformer.cabToCabResponse(cab, driver);
    }
}
