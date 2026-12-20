package com.bolibazz.shared;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Serves the React app for its client-side routes (e.g. /t/{id}/setup, /v/{code}). API paths are excluded. */
@Controller
public class SpaController {

    @GetMapping({"/", "/{first:(?!api$|v3$|swagger-ui$|assets$|icons$)[^.]*}", "/{first:(?!api$|v3$|swagger-ui$|assets$|icons$)[^.]*}/**"})
    public String index() {
        return "forward:/index.html";
    }
}
