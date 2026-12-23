package pl.printo3d.onedcutter.cutter1d.controllers.cutter;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import pl.printo3d.onedcutter.cutter1d.cut2d.Quote2D;

/**
 * Rozkrój z wyceną dla backendu Woodworks, wołany wewnątrz klastra bez konta. Nie jest dla przeglądarek: nginx nie przepuszcza
 * /api/internal/, a gdyby kiedyś przepuścił, zapytanie z nagłówkami proxy i tak dostanie 404.
 */
@RestController
public class InternalQuoteController {

    static final long BUDGET_MS = 15_000;

    @PostMapping("/internal/quote2d")
    public ResponseEntity<Quote2D.Quote> quote(@RequestBody Quote2D.Request request, HttpServletRequest http) {
        if (http.getHeader("X-Real-IP") != null || http.getHeader("X-Forwarded-For") != null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok(Quote2D.quote(request, BUDGET_MS));
    }
}
