package com.example.TripEase.service;

import com.example.TripEase.dto.request.BookingRequest;
import com.example.TripEase.dto.response.BookingResponse;
import com.example.TripEase.exception.CabUnvavailableException;
import com.example.TripEase.exception.CustomerNotFoundException;
import com.example.TripEase.model.Booking;
import com.example.TripEase.model.Cab;
import com.example.TripEase.model.Customer;
import com.example.TripEase.model.Driver;
import com.example.TripEase.repository.BookingRepository;
import com.example.TripEase.repository.CabRepository;
import com.example.TripEase.repository.CustomerRepository;
import com.example.TripEase.repository.DriverRepository;
import com.example.TripEase.transformer.BookingTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class BookingService {

    @Autowired
    CabRepository cabRepository;
    @Autowired
    CustomerRepository customerRepository;

    @Autowired
    DriverRepository driverRepository;

    @Autowired
    BookingRepository bookingRepository;

    @Autowired
    JavaMailSender javaMailSender;

    public BookingResponse bookCab(BookingRequest bookingRequest,int customerId) {
        Optional<Customer>  optionalCustomer = customerRepository.findById(customerId);
        if(optionalCustomer.isEmpty()) throw new CustomerNotFoundException("Customer not found");
        Customer customer = optionalCustomer.get();

        Cab availableCab =cabRepository.getAvailableCabRandomly();

        if(availableCab==null){
            throw new CabUnvavailableException("Cabs are Currently Unavailable");
        }

        Booking booking= BookingTransformer.bookingRequestToBooking(bookingRequest, availableCab.getPerKmRate());
        Booking savedBooking=bookingRepository.save(booking);
        availableCab.setAvailable(false);
        customer.getBookings().add(savedBooking);
        Driver driver=driverRepository.getDriverByCabId(availableCab.getCabId());

        driver.getBookings().add(savedBooking);

        Customer savedCustomer=customerRepository.save(customer);
        Driver savedDriver=driverRepository.save(driver);


        sendEmail(savedCustomer);

        return BookingTransformer.bookingToBookingResponse(savedBooking,savedCustomer,availableCab,savedDriver);
    }

    private void sendEmail(Customer customer){

        String text= "congrats"+ customer.getName()+" your cab has been booked! ";
        SimpleMailMessage simpleMailMessage = new SimpleMailMessage();
        simpleMailMessage.setFrom("tripease4@gmail.com");
        simpleMailMessage.setTo(customer.getEmailId());
        simpleMailMessage.setSubject("Cab booked");
        simpleMailMessage.setText(text);

        javaMailSender.send(simpleMailMessage);

    }
}
