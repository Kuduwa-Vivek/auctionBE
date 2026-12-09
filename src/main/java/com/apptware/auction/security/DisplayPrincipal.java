package com.apptware.auction.security;

import java.security.Principal;

public record DisplayPrincipal(String name) implements Principal {

    @Override
    public String getName() {
        return name;
    }
}
