package com.example.ordering;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.service.Reference;

@Event(topic = "orders")
public record OrderPlaced(Reference<Order> order, String customer) {
}
