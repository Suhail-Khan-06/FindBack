package com.findback.location;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/** Reference data: a named campus place with planar coordinates in metres (null for "Other"). */
@Entity
@Immutable
@Table(name = "campus_locations")
public class CampusLocation {

    public static final String OTHER = "OTHER";

    @Id
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String zone;

    @Column(name = "x_meters")
    private Integer xMeters;

    @Column(name = "y_meters")
    private Integer yMeters;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "collection_point", nullable = false)
    private boolean collectionPoint;

    protected CampusLocation() {
        // for JPA
    }

    public CampusLocation(String code, String name, String zone, Integer xMeters, Integer yMeters) {
        this.code = code;
        this.name = name;
        this.zone = zone;
        this.xMeters = xMeters;
        this.yMeters = yMeters;
    }

    public boolean hasCoordinates() {
        return getXMeters() != null && getYMeters() != null;
    }

    /**
     * Straight-line distance in metres, or null when either place has no coordinates. Uses getters on
     * {@code other} because it may be a Hibernate proxy whose fields are not initialised.
     */
    public Double distanceTo(CampusLocation other) {
        if (other == null || !hasCoordinates() || !other.hasCoordinates()) {
            return null;
        }
        return Math.hypot(getXMeters() - other.getXMeters(), getYMeters() - other.getYMeters());
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getZone() {
        return zone;
    }

    public Integer getXMeters() {
        return xMeters;
    }

    public Integer getYMeters() {
        return yMeters;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isCollectionPoint() {
        return collectionPoint;
    }
}
