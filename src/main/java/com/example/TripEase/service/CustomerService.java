package com.example.TripEase.service;


import com.example.TripEase.dto.request.CustomerRequest;
import com.example.TripEase.dto.response.CustomerResponse;
import com.example.TripEase.exception.CustomerNotFoundException;
import com.example.TripEase.model.Customer;
import com.example.TripEase.repository.CustomerRepository;
import com.example.TripEase.transformer.CustomerTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

@Service
public class CustomerService {

    @Autowired
    CustomerRepository customerRepository;

    public CustomerResponse addCustomer(CustomerRequest customerRequest) {
        //RequestDto -->Entity
        Customer customer = CustomerTransformer.customerRequestToCustomer(customerRequest);

        //saved the entity to DB
        Customer savedCustomer = customerRepository.save(customer);
        //saved entity->Response Dto

        return CustomerTransformer.customerToCustomerResponse(savedCustomer);

    }

    public CustomerResponse getCustomer(int customerId) {
        Optional<Customer> optionalCustomer = customerRepository.findById(customerId);
        if(optionalCustomer.isEmpty()){
            throw new CustomerNotFoundException("Invalid Customer Id");
        }

        Customer savedCustomer=optionalCustomer.get();

        return  CustomerTransformer.customerToCustomerResponse(savedCustomer);
    }

    // NEW API support: update a customer's profile.
    public CustomerResponse updateCustomer(int customerId, CustomerRequest request) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
        customer.setName(request.getName());
        customer.setAge(request.getAge());
        customer.setEmailId(request.getEmailId());
        customer.setGender(request.getGender());
        return CustomerTransformer.customerToCustomerResponse(customerRepository.save(customer));
    }

    // NEW API support: delete a customer's account.
    public void deleteCustomer(int customerId) {
        if (!customerRepository.existsById(customerId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found");
        }
        customerRepository.deleteById(customerId);
    }
}
