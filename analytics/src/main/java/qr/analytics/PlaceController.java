package qr.analytics;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class PlaceController {
  @GetMapping({"/places/{slug}", "/places/{slug}/"})
  public String place(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return "redirect:/";
    return "forward:/places/" + slug + "/index.html";
  }

  @GetMapping({"/places/{slug}/en", "/places/{slug}/en/"})
  public String english(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return "redirect:/";
    return "forward:/places/" + slug + "/en/index.html";
  }
}
