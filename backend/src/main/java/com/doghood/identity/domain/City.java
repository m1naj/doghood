package com.doghood.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "cities")
public class City {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 160)
    private String region;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "time_zone", nullable = false)
    private String timeZone;

    @Column(name = "is_demo", nullable = false)
    private boolean demo;

    @Column(name = "featured_order")
    private Integer featuredOrder;

    @Column(name = "is_launch_city", nullable = false)
    private boolean launchCity;

    @Column(name = "center_lat")
    private Double centerLat;

    @Column(name = "center_lon")
    private Double centerLon;

    protected City() {
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getRegion() {
        return region;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public boolean isDemo() {
        return demo;
    }

    public Integer getFeaturedOrder() {
        return featuredOrder;
    }

    public boolean isLaunchCity() {
        return launchCity;
    }

    public Double getCenterLat() {
        return centerLat;
    }

    public Double getCenterLon() {
        return centerLon;
    }
}
