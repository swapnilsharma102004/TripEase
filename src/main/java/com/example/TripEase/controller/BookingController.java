package com.example.TripEase.controller;

import com.example.TripEase.dto.request.BookingRequest;
import com.example.TripEase.dto.response.BookingResponse;
import com.example.TripEase.service.BookingService;
import com.example.TripEase.service.CabService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;

@RestController
@RequestMapping("/booking")
public class BookingController {

    @Autowired
    BookingService bookingService;

    @PostMapping("/book/customer/{customerId}")
    public BookingResponse bookCab(@Valid @RequestBody BookingRequest bookingRequest
            ,@PathVariable("customerId") int customerId) {
        return bookingService.bookCab(bookingRequest,customerId);
    }

    // NEW API: fetch booking details, including customer, cab, and driver.
    @GetMapping("/{bookingId}")
    public BookingResponse getBooking(@PathVariable int bookingId) {
        return bookingService.getBooking(bookingId);
    }

    // NEW API: fetch all rides belonging to a customer.
    @GetMapping("/customer/{customerId}")
    public PagedModel<BookingResponse> getCustomerBookings(@PathVariable int customerId,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "10") int size) {
        return new PagedModel<>(bookingService.getCustomerBookings(customerId, page, size));
    }

    // NEW API: fetch all trips assigned to a driver.
    @GetMapping("/driver/{driverId}")
    public PagedModel<BookingResponse> getDriverBookings(@PathVariable int driverId,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "10") int size) {
        return new PagedModel<>(bookingService.getDriverBookings(driverId, page, size));
    }

    // NEW API: complete a trip, finalize its fare, and make its cab available.
    @PutMapping("/{bookingId}/complete")
    public BookingResponse completeBooking(@PathVariable int bookingId) {
        return bookingService.completeBooking(bookingId);
    }

    // NEW API: cancel a booking and make its cab available.
    @PutMapping("/{bookingId}/cancel")
    public BookingResponse cancelBooking(@PathVariable int bookingId) {
        return bookingService.cancelBooking(bookingId);
    }
}
