package com.example.TripEase.repository;

import com.example.TripEase.Enum.Gender;
import com.example.TripEase.dto.response.CustomerResponse;
import com.example.TripEase.model.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Integer> {

    List<Customer> getAllByGender(Gender gender);

    List<Customer> getAllByGenderAndAge(Gender gender, int age);

    @Query("select c from Customer c where c.gender=:gender and c.age>:age")
    List<Customer> getAllByGenderAndAgeGreaterThan(@Param("gender") Gender gender,@Param("age") int age);

    @Query("select c from Customer c join c.bookings b where b.bookingId = :bookingId")
    java.util.Optional<Customer> findCustomerByBookingId(@Param("bookingId") int bookingId);
}
