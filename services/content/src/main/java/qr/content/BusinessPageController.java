package qr.content;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class BusinessPageController {
  private static final Set<String> GUEST_PARAMS =
      Set.of("brand", "entry", "lang", "print", "at", "device", "visitor");

  @GetMapping("/")
  public String home(@RequestParam Map<String, String> params) {
    if (Collections.disjoint(params.keySet(), GUEST_PARAMS)) return business();
    return "forward:/index.html";
  }

  @GetMapping({"/business", "/business/"})
  public String business() {
    return "forward:/business/index.html";
  }

  @GetMapping({"/business/demo", "/business/demo/"})
  public String demo() {
    return "forward:/business/demo/index.html";
  }

  @GetMapping({"/business/en", "/business/en/"})
  public String businessEnglish() {
    return "forward:/business/en/index.html";
  }

  @GetMapping({"/privacy", "/privacy/"})
  public String privacy() {
    return "forward:/privacy.html";
  }

  @GetMapping({"/contact", "/contact/"})
  public String contact() {
    return "forward:/contact.html";
  }
}
