package com.example.TripEase.repository;

import com.example.TripEase.model.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Integer> {

    @Query("select c from Customer c join c.bookings b where b.bookingId = :bookingId")
    Optional<Customer> findCustomerByBookingId(@Param("bookingId") int bookingId);
}
