package com.trackinv.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Forward only known React routes. Missing API paths and static files must keep their own 404s. */
@Controller
public class WebAppController {
    public static final String ASSET_DETAIL_ROUTE = "/portfolio/{assetId:[0-9]+}";
    public static final String[] ROUTES = {"/", "/login", "/register", "/verify-email", "/security", "/dashboard", "/portfolio", "/transactions",
            "/analysis", "/evolution", "/backup", "/watchlist", "/planning", "/contributions", "/market-status", "/import", "/wealth", "/wealth/accounts"};

    @GetMapping({"/", "/login", "/register", "/verify-email", "/security", "/dashboard", "/portfolio", "/transactions", "/analysis", "/evolution",
            "/backup", "/watchlist", "/planning", "/contributions", "/market-status", "/import", "/wealth", "/wealth/accounts", ASSET_DETAIL_ROUTE})
    public String index() { return "forward:/index.html"; }
}
