package com.policeacademy.backend.site;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ContactInfoController {

    public record ContactInfo(String academyName, String ownerName,
                              String ownerPhone, String address) {
    }

    private final ContactInfo contactInfo;

    public ContactInfoController(
            @Value("${app.contact.academy-name}") String academyName,
            @Value("${app.contact.owner-name}") String ownerName,
            @Value("${app.contact.owner-phone}") String ownerPhone,
            @Value("${app.contact.address}") String address) {
        this.contactInfo = new ContactInfo(academyName, ownerName, ownerPhone, address);
    }

    @GetMapping("/api/contact-info")
    public ContactInfo getContactInfo() {
        return contactInfo;
    }
}
