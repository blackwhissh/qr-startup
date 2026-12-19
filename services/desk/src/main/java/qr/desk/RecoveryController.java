package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class RecoveryController {
  private final ManageAuth auth;
  private final RecoveryService recovery;

  public RecoveryController(ManageAuth auth, RecoveryService recovery) {
    this.auth = auth;
    this.recovery = recovery;
  }

  @GetMapping("/manage/recover")
  public ResponseEntity<String> form(HttpServletRequest request) {
    return page(ManagePages.recover(auth.csrf(request), ""));
  }

  @PostMapping("/manage/recover")
  public ResponseEntity<String> request(HttpServletRequest request, @RequestParam(defaultValue = "") String email) {
    if (!auth.csrfOk(request)) return page(ManagePages.recover(auth.csrf(request), "The form expired. Try again."));
    return page(ManagePages.recover(auth.csrf(request), recovery.requestReset(email)));
  }

  @GetMapping("/manage/reset")
  public ResponseEntity<String> resetForm(HttpServletRequest request, @RequestParam(required = false) String token) {
    try {
      recovery.peek(token, "reset");
      return page(ManagePages.reset(auth.csrf(request), token, ""));
    } catch (BusinessService.ManageException failed) {
      return page(ManagePages.reset(auth.csrf(request), "", failed.getMessage()));
    }
  }

  @PostMapping("/manage/reset")
  public ResponseEntity<String> reset(
      HttpServletRequest request, @RequestParam String token, @RequestParam String password) {
    if (!auth.csrfOk(request)) return page(ManagePages.reset(auth.csrf(request), token, "The form expired. Try again."));
    try {
      recovery.reset(token, password);
      return page(ManagePages.verified("Password saved. Sign in with the new password."));
    } catch (BusinessService.ManageException failed) {
      return page(ManagePages.reset(auth.csrf(request), "", failed.getMessage()));
    }
  }

  @GetMapping("/manage/verify")
  public ResponseEntity<String> verify(@RequestParam(required = false) String token) {
    try {
      recovery.verify(token);
      return page(ManagePages.verified("Email verified. You can sign in."));
    } catch (BusinessService.ManageException failed) {
      return page(ManagePages.verified(failed.getMessage()));
    }
  }

  private static ResponseEntity<String> page(String html) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.TEXT_HTML).body(html);
  }
}
