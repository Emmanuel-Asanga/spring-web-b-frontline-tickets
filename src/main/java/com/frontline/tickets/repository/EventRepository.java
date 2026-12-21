package com.frontline.tickets.repository;

import com.frontline.tickets.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface EventRepository extends JpaRepository<Event, Long> {

    /** All events in id order, as the API has always listed them. */
    @Override
    @Query("select e from Event e order by e.id")
    List<Event> findAll();
}
