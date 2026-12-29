package com.example.TripEase.service;


import com.example.TripEase.Enum.Gender;
import com.example.TripEase.dto.request.CustomerRequest;
import com.example.TripEase.dto.response.CustomerResponse;
import com.example.TripEase.exception.CustomerNotFoundException;
import com.example.TripEase.model.Customer;
import com.example.TripEase.repository.CustomerRepository;
import com.example.TripEase.transformer.CustomerTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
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

        return  CustomerTransformer.customerToCustomerResponse(customer);

    }

    public CustomerResponse getCustomer(int customerId) {
        Optional<Customer> optionalCustomer = customerRepository.findById(customerId);
        if(optionalCustomer.isEmpty()){
            throw new CustomerNotFoundException("Invalid Customer Id");
        }

        Customer savedCustomer=optionalCustomer.get();

        return  CustomerTransformer.customerToCustomerResponse(savedCustomer);
    }

    public List<CustomerResponse> getAllByGender(Gender gender) {
        List<Customer> customers= customerRepository.getAllByGender(gender);

        List<CustomerResponse> customerResponses = new ArrayList<>();
        for (Customer customer : customers){
            customerResponses.add(CustomerTransformer.customerToCustomerResponse(customer));
        }


        return customerResponses;
    }

    public List<CustomerResponse> getAllByGenderAndAge(Gender gender, int age) {
        List<Customer> customers=customerRepository.getAllByGenderAndAge(gender,age);

        List<CustomerResponse> customerResponses = new ArrayList<>();
        for (Customer customer : customers){
            customerResponses.add(CustomerTransformer.customerToCustomerResponse(customer));
        }
        return customerResponses;


    }

    public List<CustomerResponse> getAllByGenderAndAgeGreaterThan(Gender gender, int age) {
        List<Customer> customers=customerRepository.getAllByGenderAndAgeGreaterThan(gender,age);

        List<CustomerResponse> customerResponses = new ArrayList<>();
        for (Customer customer : customers){
            customerResponses.add(CustomerTransformer.customerToCustomerResponse(customer));
        }
        return customerResponses;
    }
}
