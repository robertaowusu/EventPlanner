package com.example.eventplanner;

import java.util.List;

public class DashboardSection {

    public enum Type {
        TODAY,
        UPCOMING,
        CATEGORY
    }

    private final String title;
    private final List<Event> events;
    private final Type type;

    public DashboardSection(String title, List<Event> events, Type type) {
        this.title = title;
        this.events = events;
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public List<Event> getEvents() {
        return events;
    }

    public Type getType() {
        return type;
    }
}

