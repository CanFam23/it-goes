package com.it_goes.api.jpa.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.it_goes.api.util.RouteGeometry;
import org.locationtech.jts.geom.MultiLineString;

@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "trip")
public class Trip {

    public Trip(String title, User author, Location location, LocalDate dateOfTrip) {
        this.title = title;
        this.author = author;
        this.location = location;
        this.dateOfTrip = dateOfTrip;
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Setter
    @Column(nullable = false)
    private String title;

    @Setter
    @Lob // Tells JPA to store data in Large Object (LOB), like TEXT
    @Column(nullable = false)
    private String description;

    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "body_json", columnDefinition = "jsonb")
    private JsonNode bodyJson;

    @Setter
    @Column(nullable = false)
    private LocalDate dateOfTrip;

    @Setter
    @Column(nullable = false)
    @CreationTimestamp
    private LocalDate datePosted;

    @Setter
    @Column(nullable = false)
    @UpdateTimestamp
    private LocalDate dateUpdated;

    /** Full recorded route, one line per GPX segment, with elevation and time when the file had them. */
    @Column(nullable = true)
    private MultiLineString route;

    // Derived from route in setRoute, so the all-trips map never has to load or measure full routes.

    /** 2D, simplified copy for the all-trips map. */
    @Column(name = "route_overview")
    private MultiLineString routeOverview;

    @Column(name = "route_distance_m")
    private Double routeDistanceM;

    /** Null when the route has no elevation. */
    @Column(name = "route_climb_m")
    private Double routeClimbM;

    /** Null when the route has no elevation. */
    @Column(name = "route_descent_m")
    private Double routeDescentM;

    public void setRoute(MultiLineString route) {
        this.route = route;
        final RouteGeometry.Vertical vertical = route == null ? null : RouteGeometry.vertical(route);
        this.routeOverview = route == null ? null : RouteGeometry.overview(route);
        this.routeDistanceM = route == null ? null : RouteGeometry.distanceMeters(route);
        this.routeClimbM = vertical == null ? null : vertical.climbM();
        this.routeDescentM = vertical == null ? null : vertical.descentM();
    }

    // Bidirectional
    @Setter
    @ManyToOne
    @JoinColumn(name = "author_id")
    private User author;

    // Bidirectional
    @Setter
    @ManyToOne
    @JoinColumn(name="location_id")
    private Location location;

    // Bidirectional
    @Setter
    @ManyToOne
    @JoinColumn(name="season_id")
    private Season season;

    @Setter
    @Column
    private String coverImageKey;

    // Unidirectional
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToMany
    @JoinTable(name = "image_trip",
        joinColumns = @JoinColumn(name="trip_id"),
        inverseJoinColumns = @JoinColumn(name="image_id")
    )
    private final Set<Image> images = new HashSet<>();

    // Bidirectional, users involved in the trip
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToMany
    @JoinTable(name = "trip_users",
        joinColumns = @JoinColumn(name="trip_id"),
        inverseJoinColumns = @JoinColumn(name="user_id")
    )
    private final Set<User> users = new HashSet<>();

    public Set<Image> getImages(){
        return Collections.unmodifiableSet(images);
    }

    public boolean addImage(Image img){
        return images.add(img);
    }

    public boolean removeImage(Image img){
        return images.remove(img);
    }

    public Set<User> getUsers(){
        return Collections.unmodifiableSet(users);
    }

    public boolean addUser(User user){
        if (user == null || (author != null && Objects.equals(author.getUsername(), user.getUsername()))
                || users.stream().anyMatch(existing -> Objects.equals(existing.getUsername(), user.getUsername()))) {
            return false;
        }
        return users.add(user);
    }

    public boolean removeUser(User user){
        return users.remove(user);
    }
}
