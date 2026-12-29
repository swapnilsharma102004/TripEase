package com.example.TripEase.controller;

import com.example.TripEase.dto.request.DriverRequest;
import com.example.TripEase.dto.response.DriverResponse;
import com.example.TripEase.service.DriverService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/driver")
public class DriverController {

    @Autowired
    DriverService driverService;

    @PostMapping("/add-driver")
    public DriverResponse addDriver(@Valid @RequestBody DriverRequest driverRequest){
        return driverService.addDriver(driverRequest);
    }

    // NEW API: fetch a driver profile and their assigned cab, if any.
    @GetMapping("/{driverId}")
    public DriverResponse getDriver(@PathVariable int driverId) {
        return driverService.getDriver(driverId);
    }
}
