package com.example.TripEase.repository;

import com.example.TripEase.model.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Integer> {

    @Query(value = "select b from Customer c join c.bookings b where c.customerId = :customerId order by b.bookingId desc",
            countQuery = "select count(b) from Customer c join c.bookings b where c.customerId = :customerId")
    Page<Booking> findCustomerBookings(@Param("customerId") int customerId, Pageable pageable);

    @Query(value = "select b from Driver d join d.bookings b where d.driverId = :driverId order by b.bookingId desc",
            countQuery = "select count(b) from Driver d join d.bookings b where d.driverId = :driverId")
    Page<Booking> findDriverBookings(@Param("driverId") int driverId, Pageable pageable);

}
