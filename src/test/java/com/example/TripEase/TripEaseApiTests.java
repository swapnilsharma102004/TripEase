package com.example.TripEase;

import com.example.TripEase.Enum.Gender;
import com.example.TripEase.model.Customer;
import com.example.TripEase.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tripease;MODE=MySQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.open-in-view=false",
        "tripease.security.username=integration-admin",
        "tripease.security.password=integration-test-password"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TripEaseApiTests {
    private static final String RIDE = """
            {"pickup":"Station","destination":"Airport","tripDistanceInKm":12.5}
            """;
    private static final String CAB = """
            {"cabNumber":"TRIP-1","cabModel":"Sedan","perKmRate":4}
            """;
    private static final String DRIVER = """
            {"name":"Avery","age":35,"emailId":"avery@example.com"}
            """;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CustomerRepository customers;

    @TestConfiguration(proxyBeanMethods = false)
    static class MailTestConfiguration {
        @Bean
        JavaMailSender testMailSender() {
            return new JavaMailSenderImpl() {
                @Override
                public void send(SimpleMailMessage... messages) {
                    // Keep booking confirmation emails inside the test process.
                }
            };
        }
    }

    @Test
    void completesAndCancelsTripsAndPaginatesBothHistories() throws Exception {
        int customer = createCustomer();
        int driver = createDriver();
        int cab = registerCab(driver);
        int first = book(customer);

        mvc.perform(get("/booking/{id}", first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(first))
                .andExpect(jsonPath("$.tripStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.billAmount").value(50.0))
                .andExpect(jsonPath("$.customerResponse.name").value("Sam"))
                .andExpect(jsonPath("$.cabResponse.cabId").value(cab))
                .andExpect(jsonPath("$.cabResponse.driver.driverId").value(driver));
        mvc.perform(get("/cab/available")).andExpect(jsonPath("$").isEmpty());
        mvc.perform(asAdmin(put("/booking/{id}/complete", first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.billAmount").value(50.0))
                .andExpect(jsonPath("$.cabResponse.available").value(true));
        mvc.perform(get("/cab/available")).andExpect(jsonPath("$[0].cabId").value(cab));

        int second = book(customer);
        mvc.perform(put("/booking/{id}/cancel", first))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
        mvc.perform(get("/cab/available")).andExpect(jsonPath("$").isEmpty());
        mvc.perform(put("/booking/{id}/cancel", second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.cabResponse.available").value(true));
        mvc.perform(asAdmin(put("/booking/{id}/complete", second))).andExpect(status().isConflict());
        mvc.perform(get("/cab/available")).andExpect(jsonPath("$[0].cabId").value(cab));

        String[] histories = {"/booking/customer/" + customer, "/booking/driver/" + driver};
        for (String history : histories) {
            mvc.perform(get(history))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.page.size").value(10))
                    .andExpect(jsonPath("$.page.totalElements").value(2))
                    .andExpect(jsonPath("$.content[0].bookingId").value(second));
            mvc.perform(get(history).param("page", "1").param("size", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.page.number").value(1))
                    .andExpect(jsonPath("$.page.totalPages").value(2))
                    .andExpect(jsonPath("$.content.length()").value(1))
                    .andExpect(jsonPath("$.content[0].bookingId").value(first))
                    .andExpect(jsonPath("$.content[0].tripStatus").value("COMPLETED"));
        }
    }

    @Test
    void managesDriverProfileCabAvailabilityAndCustomerCrud() throws Exception {
        int customer = id(mvc.perform(post("/customer/add-customer").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Sam","age":30,"emailId":"sam@example.com","gender":"other"}
                                """))
                .andExpect(status().isOk()).andReturn(), "customerId");
        mvc.perform(get("/customer/{id}", customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value(customer))
                .andExpect(jsonPath("$.name").value("Sam"));
        int driver = createDriver();
        mvc.perform(get("/driver/{id}", driver))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cabResponse").doesNotExist());
        int cab = registerCab(driver);
        mvc.perform(get("/driver/{id}", driver))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Avery"))
                .andExpect(jsonPath("$.cabResponse.cabId").value(cab));
        mvc.perform(asAdmin(patch("/cab/{id}/availability", cab)).param("available", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
        mvc.perform(get("/cab/available")).andExpect(jsonPath("$").isEmpty());
        mvc.perform(asAdmin(patch("/cab/{id}/availability", cab)).param("available", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
        mvc.perform(get("/cab/available")).andExpect(jsonPath("$[0].cabId").value(cab));
        mvc.perform(put("/customer/{id}", customer).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Sam Updated","age":31,"emailId":"updated@example.com","gender":"other"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Sam Updated"));
        mvc.perform(get("/customer/get/customer-id/{id}", customer))
                .andExpect(jsonPath("$.emailId").value("updated@example.com"));
        mvc.perform(asAdmin(delete("/customer/{id}", customer))).andExpect(status().is2xxSuccessful());
        mvc.perform(get("/customer/{id}", customer)).andExpect(status().isNotFound());
        mvc.perform(get("/customer/get/gender/other")).andExpect(status().isNotFound());
        mvc.perform(get("/customer/get").param("gender", "other").param("age", "30"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/customer/get-by-age-greater-than").param("gender", "other").param("age", "30"))
                .andExpect(status().isNotFound());
    }

    @Test
    void reportsMissingRecordsAndUnavailableCabsAsJson() throws Exception {
        mvc.perform(get("/customer/get/customer-id/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Invalid Customer Id"));
        mvc.perform(post("/cab/register-cab/driver/999").contentType(MediaType.APPLICATION_JSON).content(CAB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Invalid Driver Id"));
        mvc.perform(post("/booking/book/customer/{id}", createCustomer())
                        .contentType(MediaType.APPLICATION_JSON).content(RIDE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cabs are currently unavailable"));
        for (String path : new String[]{"/booking/999", "/booking/customer/999", "/booking/driver/999", "/driver/999"}) {
            mvc.perform(get(path)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.path").value(path));
        }
        mvc.perform(asAdmin(patch("/cab/999/availability")).param("available", "true")).andExpect(status().isNotFound());
        mvc.perform(asAdmin(put("/booking/999/complete"))).andExpect(status().isNotFound());
        mvc.perform(put("/booking/999/cancel")).andExpect(status().isNotFound());
        mvc.perform(asAdmin(delete("/customer/999"))).andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidBodiesAndPageParameters() throws Exception {
        mvc.perform(post("/booking/book/customer/999").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.pickup").exists())
                .andExpect(jsonPath("$.validationErrors.tripDistanceInKm").exists());
        mvc.perform(post("/cab/register-cab/driver/999").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.perKmRate").exists());
        mvc.perform(asAdmin(post("/driver/add-driver")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.age").exists());
        mvc.perform(put("/customer/999").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":" ","age":0,"emailId":"invalid"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.name").exists())
                .andExpect(jsonPath("$.validationErrors.age").exists())
                .andExpect(jsonPath("$.validationErrors.emailId").exists())
                .andExpect(jsonPath("$.validationErrors.gender").exists());
        mvc.perform(post("/customer/add-customer").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request body is missing or malformed"));
        mvc.perform(get("/booking/customer/999").param("page", "-1"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        mvc.perform(get("/booking/driver/999").param("size", "101"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        mvc.perform(get("/booking/customer/999").param("size", "bad"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Invalid value for size"));
    }

    @Test
    void keepsDemoPagesPublicAndRequiresBasicAuthForAdminActions() throws Exception {
        for (String path : new String[]{"/", "/index.html", "/style.css", "/app.js", "/v3/api-docs", "/cab/available"}) {
            mvc.perform(get(path)).andExpect(status().isOk());
        }
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());

        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{
                delete("/customer/999"), put("/booking/999/complete"),
                patch("/cab/999/availability").param("available", "true"),
                post("/driver/add-driver").contentType(MediaType.APPLICATION_JSON).content(DRIVER)
        }) {
            mvc.perform(request).andExpect(status().isUnauthorized())
                    .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE))
                    .andExpect(result -> assertNull(result.getRequest().getSession(false)));
        }
        mvc.perform(delete("/customer/999").header(HttpHeaders.AUTHORIZATION, basic("wrong-password")))
                .andExpect(status().isUnauthorized());
        mvc.perform(asAdmin(delete("/customer/999")))
                .andExpect(status().isNotFound())
                .andExpect(result -> assertNull(result.getRequest().getSession(false)));
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, basic("integration-test-password"));
    }

    private static String basic(String password) {
        byte[] credentials = ("integration-admin:" + password).getBytes(StandardCharsets.UTF_8);
        return "Basic " + Base64.getEncoder().encodeToString(credentials);
    }

    private int createCustomer() {
        return customers.save(Customer.builder()
                .name("Sam").age(30).emailId("sam@example.com").gender(Gender.other).build()).getCustomerId();
    }

    private int createDriver() throws Exception {
        return id(mvc.perform(asAdmin(post("/driver/add-driver")).contentType(MediaType.APPLICATION_JSON).content(DRIVER))
                .andExpect(status().isOk()).andReturn(), "driverId");
    }

    private int registerCab(int driver) throws Exception {
        return id(mvc.perform(post("/cab/register-cab/driver/{id}", driver)
                        .contentType(MediaType.APPLICATION_JSON).content(CAB))
                .andExpect(status().isOk()).andReturn(), "cabId");
    }

    private int book(int customer) throws Exception {
        return id(mvc.perform(post("/booking/book/customer/{id}", customer)
                        .contentType(MediaType.APPLICATION_JSON).content(RIDE))
                .andExpect(status().isOk()).andReturn(), "bookingId");
    }

    private int id(MvcResult result, String field) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).required(field).asInt();
    }
}
