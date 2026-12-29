package com.example.TripEase.repository;

import com.example.TripEase.model.Cab;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CabRepository extends JpaRepository<Cab,Integer> {

    @Query("select c from Cab c where c.available=true order by rand() limit 1")
    Cab getAvailableCabRandomly();

    // NEW API support: list the current available cab supply.
    List<Cab> findAllByAvailableTrue();
}
