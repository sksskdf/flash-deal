package com.flashdeal.app.infrastructure.adapter.out.persistence.documents;

public class AddressDocument {
    private String street;
    private String city;
    private String zipCode;
    private String country;
    private String state;
    private String detailAddress;

    public AddressDocument(String street, String city, String zipCode, String country, String state, String detailAddress) {
        this.street = street;
        this.city = city;
        this.zipCode = zipCode;
        this.country = country;
        this.state = state;
        this.detailAddress = detailAddress;
    }

    public String getStreet() { return street; }
    public String getCity() { return city; }
    public String getZipCode() { return zipCode; }
    public String getCountry() { return country; }
    public String getState() { return state; }
    public String getDetailAddress() { return detailAddress; }
}
