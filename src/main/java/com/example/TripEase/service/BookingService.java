package com.example.TripEase.service;

import com.example.TripEase.dto.request.BookingRequest;
import com.example.TripEase.dto.response.BookingResponse;
import com.example.TripEase.exception.CabUnavailableException;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    @Autowired
    CabRepository cabRepository;
    @Autowired
    CustomerRepository customerRepository;

    @Autowired
    DriverRepository driverRepository;

    @Autowired
    BookingRepository bookingRepository;

    @Autowired
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Autowired
    @Qualifier("applicationTaskExecutor")
    private ObjectProvider<AsyncTaskExecutor> emailExecutorProvider;

    @Value("${tripease.booking.email-enabled:true}")
    private boolean bookingEmailEnabled;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Transactional
    public BookingResponse bookCab(BookingRequest bookingRequest,int customerId) {
        Optional<Customer>  optionalCustomer = customerRepository.findById(customerId);
        if(optionalCustomer.isEmpty()) throw new CustomerNotFoundException("Customer not found");
        Customer customer = optionalCustomer.get();

        Cab availableCab =cabRepository.getAvailableCabRandomly();

        if(availableCab==null){
            throw new CabUnavailableException("Cabs are currently unavailable");
        }

        Booking booking= BookingTransformer.bookingRequestToBooking(bookingRequest, availableCab.getPerKmRate());
        Booking savedBooking=bookingRepository.save(booking);
        availableCab.setAvailable(false);
        customer.getBookings().add(savedBooking);
        Driver driver=driverRepository.getDriverByCabId(availableCab.getCabId());

        driver.getBookings().add(savedBooking);

        Customer savedCustomer=customerRepository.save(customer);
        Driver savedDriver=driverRepository.save(driver);


        queueConfirmation(savedCustomer);

        return BookingTransformer.bookingToBookingResponse(savedBooking,savedCustomer,availableCab,savedDriver);
    }

    // NEW API support: fetch one booking with its customer, cab, and driver.
    @Transactional(readOnly = true)
    public BookingResponse getBooking(int bookingId) {
        Booking booking = getBookingEntity(bookingId);
        Customer customer = customerRepository.findCustomerByBookingId(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking customer not found"));
        Driver driver = driverRepository.findDriverByBookingId(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking driver not found"));
        return toResponse(booking, customer, driver);
    }

    // NEW API support: return a customer's booking history.
    @Transactional(readOnly = true)
    public Page<BookingResponse> getCustomerBookings(int customerId, int page, int size) {
        Pageable pageable = historyPage(page, size);
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
        return bookingRepository.findCustomerBookings(customerId, pageable)
                .map(booking -> toResponse(booking, customer, findDriver(booking.getBookingId())));
    }

    // NEW API support: return a driver's trip history.
    @Transactional(readOnly = true)
    public Page<BookingResponse> getDriverBookings(int driverId, int page, int size) {
        Pageable pageable = historyPage(page, size);
        Driver driver = driverRepository.findById(driverId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Driver not found"));
        return bookingRepository.findDriverBookings(driverId, pageable)
                .map(booking -> toResponse(booking, findCustomer(booking.getBookingId()), driver));
    }

    // NEW API support: finalize the fare and release the cab when a trip completes.
    @Transactional
    public BookingResponse completeBooking(int bookingId) {
        Booking booking = getBookingEntity(bookingId);
        ensureInProgress(booking);
        Customer customer = findCustomer(bookingId);
        Driver driver = findDriver(bookingId);
        Cab cab = requireCab(driver);

        booking.setBillAmount(booking.getTripDistanceInKm() * cab.getPerKmRate());
        booking.setTripStatus(com.example.TripEase.Enum.TripStatus.COMPLETED);
        cab.setAvailable(true);
        bookingRepository.save(booking);
        cabRepository.save(cab);
        return toResponse(booking, customer, driver);
    }

    // NEW API support: cancel an in-progress booking and release its cab.
    @Transactional
    public BookingResponse cancelBooking(int bookingId) {
        Booking booking = getBookingEntity(bookingId);
        ensureInProgress(booking);
        Customer customer = findCustomer(bookingId);
        Driver driver = findDriver(bookingId);
        Cab cab = requireCab(driver);

        booking.setTripStatus(com.example.TripEase.Enum.TripStatus.CANCELLED);
        cab.setAvailable(true);
        bookingRepository.save(booking);
        cabRepository.save(cab);
        return toResponse(booking, customer, driver);
    }

    private Booking getBookingEntity(int bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    private Pageable historyPage(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Page must be non-negative, size must be between 1 and 100, and the page offset must fit in an integer");
        }
        return PageRequest.of(page, size);
    }

    private Customer findCustomer(int bookingId) {
        return customerRepository.findCustomerByBookingId(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking customer not found"));
    }

    private Driver findDriver(int bookingId) {
        return driverRepository.findDriverByBookingId(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking driver not found"));
    }

    private Cab requireCab(Driver driver) {
        if (driver.getCab() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Driver has no assigned cab");
        }
        return driver.getCab();
    }

    private void ensureInProgress(Booking booking) {
        if (booking.getTripStatus() != com.example.TripEase.Enum.TripStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only in-progress bookings can be completed or cancelled");
        }
    }

    private BookingResponse toResponse(Booking booking, Customer customer, Driver driver) {
        return BookingTransformer.bookingToBookingResponse(booking, customer, requireCab(driver), driver);
    }

    private void queueConfirmation(Customer customer) {
        if (!bookingEmailEnabled || mailUsername == null || mailUsername.isBlank()
                || mailPassword == null || mailPassword.isBlank()) {
            return;
        }

        String recipient = customer.getEmailId();
        String customerName = customer.getName();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    emailExecutorProvider.getObject().execute(() -> sendEmail(recipient, customerName));
                } catch (RuntimeException e) {
                    log.warn("Could not queue booking confirmation email ({})", e.getClass().getSimpleName());
                }
            }
        });
    }

    private void sendEmail(String recipient, String customerName) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom("tripease4@gmail.com");
            message.setTo(recipient);
            message.setSubject("Cab booked");
            message.setText("Congrats " + customerName + ", your cab has been booked!");
            mailSenderProvider.getObject().send(message);
        } catch (Exception e) {
            log.warn("Could not send booking confirmation email ({})", e.getClass().getSimpleName());
        }
    }
}
