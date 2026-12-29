package com.example.TripEase.controller;

import com.example.TripEase.dto.request.CabRequest;
import com.example.TripEase.dto.response.CabResponse;
import com.example.TripEase.dto.response.DriverResponse;
import com.example.TripEase.service.CabService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/cab")
public class CabController {

    @Autowired
    CabService cabService;


    @PostMapping("/register-cab/driver/{driverId}")
    public CabResponse registerCab(@Valid @RequestBody CabRequest cabRequest,
                                   @PathVariable("driverId") int driverId) {
        return cabService.registerCab(cabRequest,driverId);

    }

    // NEW API: list all cabs that riders can currently book.
    @GetMapping("/available")
    public List<CabResponse> getAvailableCabs() {
        return cabService.getAvailableCabs();
    }

    // NEW API: let the assigned driver manually set a cab's online availability.
    @PatchMapping("/{cabId}/availability")
    public CabResponse setCabAvailability(@PathVariable int cabId, @RequestParam boolean available) {
        return cabService.setCabAvailability(cabId, available);
    }
}
