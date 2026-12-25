package com.cornspies.fusionfactions.shop;

import java.util.List;

import com.google.gson.JsonElement;

// A shop of the server (D121): its title and what it deals in, as in its file (Shops). It never runs out of anything.
// unreadable: offers in the file that make no sense to this server, such as items of a mod that is gone. Nobody sees them, but they
// stay in the file.
public record Shop(String title, List<ShopOffer> offers, List<JsonElement> unreadable) {
    public static final int MAX_OFFERS = 1000;
    public static final int MAX_TITLE_LENGTH = 32;

    public Shop {
        offers = List.copyOf(offers);
        unreadable = List.copyOf(unreadable);
    }

    public Shop withTitle(String title) {
        return new Shop(title, this.offers, this.unreadable);
    }

    public Shop withOffers(List<ShopOffer> offers) {
        return new Shop(this.title, offers, this.unreadable);
    }
}
