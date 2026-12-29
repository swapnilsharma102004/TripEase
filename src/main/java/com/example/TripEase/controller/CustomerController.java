package com.example.TripEase.controller;


import com.example.TripEase.dto.request.CustomerRequest;
import com.example.TripEase.dto.response.CustomerResponse;
import com.example.TripEase.service.CustomerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/customer")
public class CustomerController {

    @Autowired
    CustomerService customerService;

    @PostMapping("/add-customer")
    public CustomerResponse addCustomer(@Valid @RequestBody CustomerRequest customerRequest) {
        return customerService.addCustomer(customerRequest);
    }

    // NEW API: replace the customer's profile fields.
    @PutMapping("/{customerId:[0-9]+}")
    public CustomerResponse updateCustomer(@PathVariable int customerId,
                                           @Valid @RequestBody CustomerRequest customerRequest) {
        return customerService.updateCustomer(customerId, customerRequest);
    }

    // NEW API: delete a customer by ID.
    @DeleteMapping("/{customerId:[0-9]+}")
    public void deleteCustomer(@PathVariable int customerId) {
        customerService.deleteCustomer(customerId);
    }

    // NEW API: fetch a rider's profile by customer ID.
    @GetMapping({"/{customerId:[0-9]+}", "/get/customer-id/{customerId}"})
    public CustomerResponse getCustomer(@PathVariable("customerId") int customerId) {
        return customerService.getCustomer(customerId);
    }
}
