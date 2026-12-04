package com.findback.location;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Locations")
public class LocationController {

    public record LocationDto(String code, String name, String zone, boolean collectionPoint) {}

    private final CampusLocationRepository locations;

    public LocationController(CampusLocationRepository locations) {
        this.locations = locations;
    }

    @GetMapping("/api/locations")
    @Operation(summary = "Campus locations used in reports (collection points are safe handover spots)")
    public ResponseEntity<List<LocationDto>> list() {
        List<LocationDto> body = locations.findAllByOrderBySortOrderAsc().stream()
                .map(l -> new LocationDto(l.getCode(), l.getName(), l.getZone(), l.isCollectionPoint()))
                .toList();
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS)).body(body);
    }
}
