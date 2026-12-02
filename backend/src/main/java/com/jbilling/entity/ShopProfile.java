package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Shop details printed on every invoice. */
@Entity
@Table(name = "shop_profiles")
@Getter
@Setter
public class ShopProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @OneToOne(optional = false)
    @JoinColumn(name = "user_id", unique = true)
    private User user;

    private String shopName;
    private String tagline;
    private String addressLine1;
    private String addressLine2;
    private String city;
    private String state;
    private String stateCode;
    private String pincode;
    private String gstin;
    private String pan;
    private String phone;
    private String altPhone;
    private String email;
    private String website;
    private String bisLicenseNo;

    /** Logo stored as a data URL (base64). */

    @Column(columnDefinition = "LONGTEXT")
    private String logo;

    /** Authorised signature image as a data URL (optional). */

    @Column(columnDefinition = "LONGTEXT")
    private String signature;

    // Bank details (optional, printed on invoice)
    private String bankName;
    private String accountName;
    private String accountNumber;
    private String ifsc;
    private String upiId;
}
