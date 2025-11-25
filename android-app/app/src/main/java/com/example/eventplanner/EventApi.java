package com.example.eventplanner;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;

public interface EventApi {

    @GET("events")
    Call<List<Event>> getEvents();

    @POST("events")
    Call<Event> createEvent(@Body Event event);

    @PUT("events/{id}")
    Call<Event> updateEvent(@Path("id") long id, @Body Event event);

    @DELETE("events/{id}")
    Call<Void> deleteEvent(@Path("id") long id);
}

