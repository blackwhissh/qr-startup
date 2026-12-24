package qr.desk;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ManageFilter extends OncePerRequestFilter {
  private final ManageAuth auth;
  private final AccessPolicy access;
  private final EntitlementService entitlements;

  public ManageFilter(ManageAuth auth, AccessPolicy access, EntitlementService entitlements) {
    this.auth = auth;
    this.access = access;
    this.entitlements = entitlements;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    // Read the body as UTF-8 before any scope check. This filter runs first, and
    // parsing form fields earlier would lock in the servlet default (ISO-8859-1).
    if (request.getCharacterEncoding() == null) {
      request.setCharacterEncoding(StandardCharsets.UTF_8.name());
    }
    String path = path(request);
    if (mutation(request) && deskSurface(path) && !auth.sameOrigin(request)) {
      denyForeignOrigin(response, path);
      return;
    }
    if (!protectedPath(path)) {
      chain.doFilter(request, response);
      return;
    }
    Account account = auth.current(request);
    if (account == null) {
      deny(request, response, path);
      return;
    }
    if (!account.operator()
        && (path.startsWith("/manage/onboarding") || path.equals("/manage/logout"))) {
      chain.doFilter(request, response);
      return;
    }
    if (!account.operator() && forbidden(request, path, account)) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN);
      return;
    }
    if (!account.operator() && mutation(request) && trialLocked(request, path, account)) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN, "The trial has ended.");
      return;
    }
    chain.doFilter(request, response);
  }

  private static boolean protectedPath(String path) {
    if (path.equals("/manage/login")
        || path.equals("/manage/invite")
        || path.equals("/manage/recover")
        || path.equals("/manage/reset")
        || path.equals("/manage/verify")
        || path.equals("/manage/receipt")
        || path.equals("/api/billing/webhook")
        || path.equals("/manage/signup")) {
      return false;
    }
    if (path.equals("/manage") || path.startsWith("/manage/")) return true;
    if (path.equals("/analytics") || path.startsWith("/desk")) return true;
    if (path.equals("/api/companies")
        || path.startsWith("/api/analytics")
        || path.startsWith("/api/reviews")
        || path.startsWith("/api/privacy")
        || path.startsWith("/api/billing")
        || path.startsWith("/api/account")
        || path.equals("/api/locations")
        || path.startsWith("/api/locations/")) {
      return true;
    }
    return false;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = path(request);
    return path.equals("/manage") && "GET".equalsIgnoreCase(request.getMethod());
  }

  /**
   * QR-21: owners may only touch their own company. Missing or ambiguous company/slug
   * parameters fail closed on scoped routes. Operator-only mutations stay operator-only.
   */
  private boolean forbidden(HttpServletRequest request, String path, Account account) {
    if ("POST".equalsIgnoreCase(request.getMethod())
        && (path.equals("/manage/businesses")
            || path.equals("/manage/password")
            || path.equals("/api/reviews/sync"))) {
      return true;
    }
    if (path.startsWith("/manage/demo-activity")) {
      return true;
    }
    if (access.slugs(account).isEmpty()) return true;

    ScopeParam company = scopeParam(request, "company");
    ScopeParam slug = scopeParam(request, "slug");

    if (company.kind == Kind.MISSING && slug.kind == Kind.MISSING) {
      if (requiresExplicitScope(path)) return true;
      String own = access.primarySlug(account);
      return own.isEmpty() || !access.allows(account, own, capability(request, path));
    }
    if (company.kind == Kind.BAD || slug.kind == Kind.BAD) return true;
    AccessPolicy.Capability capability = capability(request, path);
    if (company.kind == Kind.VALUE && !access.allows(account, company.value, capability)) return true;
    if (slug.kind == Kind.VALUE && !access.allows(account, slug.value, capability)) return true;
    return false;
  }

  private static AccessPolicy.Capability capability(HttpServletRequest request, String path) {
    if (path.startsWith("/manage/billing")
        || path.startsWith("/api/billing")
        || path.equals("/api/locations")) {
      return AccessPolicy.Capability.BILLING;
    }
    if (path.startsWith("/api/privacy")
        || path.startsWith("/api/account")
        || path.startsWith("/manage/account")
        || path.equals("/api/analytics/export")
        || path.startsWith("/api/analytics/export")
        || path.startsWith("/api/analytics/weekly/export")) {
      return AccessPolicy.Capability.EXPORT;
    }
    if (path.equals("/manage/placements/report")) {
      return AccessPolicy.Capability.VIEW;
    }
    if (path.startsWith("/manage/availability")) {
      return AccessPolicy.Capability.AVAILABILITY;
    }
    if (path.startsWith("/manage/handover")) {
      return AccessPolicy.Capability.HANDOVER;
    }
    if (path.startsWith("/manage/google") || path.startsWith("/api/google")) {
      return AccessPolicy.Capability.EDIT;
    }
    if (path.startsWith("/manage/edit")
        || path.startsWith("/manage/prices")
        || path.startsWith("/manage/setup")
        || path.startsWith("/manage/placements")
        || path.startsWith("/manage/passport")
        || path.startsWith("/manage/suppliers")
        || path.startsWith("/manage/margins")
        || path.startsWith("/manage/pos")
        || path.startsWith("/manage/discrepancies")
        || path.startsWith("/manage/leaks")
        || path.startsWith("/manage/waste")
        || path.startsWith("/manage/group")
        || path.startsWith("/manage/promotion")
        || path.startsWith("/manage/roster")
        || path.startsWith("/manage/rush")
        || path.startsWith("/manage/offer")
        || path.startsWith("/manage/network")
        || path.startsWith("/manage/bill-check")
        || path.startsWith("/manage/loyalty")
        || path.startsWith("/manage/response")
        || path.startsWith("/manage/retention")
        || path.startsWith("/manage/review-check")
        || path.equals("/manage/revert")) {
      return AccessPolicy.Capability.EDIT;
    }
    return AccessPolicy.Capability.VIEW;
  }

  /** Analytics and reviews need an explicit tenant; edit binds the signed-in owner when slug is omitted. */
  private static boolean requiresExplicitScope(String path) {
    if (path.startsWith("/api/analytics")) return true;
    if (path.equals("/api/reviews") || path.startsWith("/api/reviews/")) return true;
    if (path.startsWith("/api/privacy")) return true;
    if (path.startsWith("/api/account")) return true;
    return false;
  }

  private static ScopeParam scopeParam(HttpServletRequest request, String name) {
    String[] values = request.getParameterValues(name);
    if (values == null || values.length == 0) return ScopeParam.MISSING;
    if (values.length != 1) return ScopeParam.BAD;
    String value = values[0] == null ? "" : values[0].trim();
    if (value.isEmpty()) return ScopeParam.BAD;
    if (!value.equals(value.toLowerCase(Locale.ROOT)) || !value.matches("[a-z0-9-]{2,40}")) {
      return ScopeParam.BAD;
    }
    return new ScopeParam(Kind.VALUE, value);
  }

  private static void deny(HttpServletRequest request, HttpServletResponse response, String path) throws IOException {
    if (path.startsWith("/api/")) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      response.setContentType("application/json");
      response.getWriter().write("{\"message\":\"Sign in required. Open Management and sign in, then return here.\"}");
      return;
    }
    response.sendRedirect(request.getContextPath() + "/manage");
  }

  private static void denyForeignOrigin(HttpServletResponse response, String path) throws IOException {
    if (path.startsWith("/api/")) {
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      response.setContentType("application/json");
      response.getWriter().write("{\"message\":\"Cross-origin request blocked.\"}");
      return;
    }
    response.sendError(HttpServletResponse.SC_FORBIDDEN);
  }

  private boolean trialLocked(HttpServletRequest request, String path, Account account) {
    if (path.startsWith("/api/billing") || path.startsWith("/manage/billing")) return false;
    if (path.equals("/manage/login") || path.equals("/manage/logout")) return false;
    String slug = request.getParameter("slug");
    if (slug == null || slug.isBlank()) slug = request.getParameter("company");
    if (slug == null || slug.isBlank()) slug = access.primarySlug(account);
    return slug != null && !slug.isBlank() && entitlements.expired(slug);
  }

  private static boolean mutation(HttpServletRequest request) {
    String method = request.getMethod();
    return "POST".equalsIgnoreCase(method)
        || "PUT".equalsIgnoreCase(method)
        || "PATCH".equalsIgnoreCase(method)
        || "DELETE".equalsIgnoreCase(method);
  }

  private static boolean deskSurface(String path) {
    if (path.equals("/manage") || path.startsWith("/manage/")) return true;
    if (path.equals("/analytics") || path.startsWith("/desk")) return true;
    if (path.equals("/api/companies")
        || path.startsWith("/api/analytics")
        || path.startsWith("/api/reviews")
        || path.startsWith("/api/privacy")
        || path.startsWith("/api/billing")
        || path.startsWith("/api/account")
        || path.equals("/api/locations")
        || path.startsWith("/api/locations/")) {
      return true;
    }
    return false;
  }

  private static String path(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String context = request.getContextPath();
    if (context != null && !context.isEmpty() && uri.startsWith(context)) uri = uri.substring(context.length());
    return uri;
  }

  private enum Kind {
    MISSING,
    BAD,
    VALUE
  }

  private record ScopeParam(Kind kind, String value) {
    static final ScopeParam MISSING = new ScopeParam(Kind.MISSING, "");
    static final ScopeParam BAD = new ScopeParam(Kind.BAD, "");
  }
}
