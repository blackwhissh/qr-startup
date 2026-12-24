package qr.desk;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

final class ManagePages {
  private ManagePages() {}

  static String login(String csrf, String error) {
    return layout(
        "Sign in",
        """
        <div class="login-shell">
          <main class="card">
            <div class="brand-lockup">
              <img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="44" height="44">
              <b>Karte</b>
            </div>
            <p class="kicker">Management</p>
            <h1>Sign in</h1>
            <p class="lede">This page is for the business owner. Guests use the public page and the card, not this address.</p>
            %s
            <form method="post" action="/manage/login">
              <input type="hidden" name="csrf" value="%s">
              <label>Email <input name="email" type="email" autocomplete="username" required></label>
              <label>Password <input name="password" type="password" autocomplete="current-password" required></label>
              <button type="submit">Sign in</button>
            </form>
            <p><a href="/manage/recover">Forgot password</a></p>
            <p><a href="/manage/signup">Create an account</a></p>
          </main>
        </div>
        """
            .formatted(error(error), esc(csrf)));
  }

  static String operator(
      String csrf, String error, BusinessService.Draft draft, String requestKey, List<BusinessRow> rows) {
    BusinessService.Draft values =
        draft == null ? new BusinessService.Draft("", "restaurant", "", "", "", "", "", requestKey) : draft;
    String key =
        requestKey == null || requestKey.isBlank()
            ? (values.requestKey() == null || values.requestKey().isBlank()
                ? BusinessService.newRequestKey()
                : values.requestKey())
            : requestKey;
    return layout(
        "Add a business",
        """
        <header class="bar">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>Karte</b></a>
          <nav>
            <a href="/analytics">Analytics</a>
            <a href="/manage/demo-activity">Demo activity</a>
            <a href="/manage/metrics">Commercial metrics</a>
            %s
          </nav>
        </header>
        <main class="wrap">
          <section class="card">
            <p class="kicker">Operator</p>
            <h1>Add a business</h1>
            <p class="lede">You are the only person who can add a place. The owner then signs in at this same address and sees only that business. The password is shown once.</p>
            %s
            <form method="post" action="/manage/businesses" autocomplete="off">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="requestKey" value="%s">
              <label>Business name <input name="name" required maxlength="80" value="%s"></label>
              <label>Kind
                <select name="kind">
                  %s
                </select>
              </label>
              <label>City <input name="city" required maxlength="60" value="%s"></label>
              <label>Street <input name="street" required maxlength="120" value="%s"></label>
              <label>Phone <input name="phone" type="tel" required maxlength="24" value="%s"></label>
              <label>What guests should know <textarea name="description" required maxlength="400" rows="4">%s</textarea></label>
              <label>Owner email <input name="email" type="email" required maxlength="200" value="%s"></label>
              <button type="submit">Create business</button>
            </form>
          </section>
          <section>
            <h2>Businesses</h2>
            %s
          </section>
        </main>
        """
            .formatted(
                signOut(csrf),
                error(error),
                esc(csrf),
                esc(key),
                esc(values.name()),
                options(values.kindId()),
                esc(values.city()),
                esc(values.street()),
                esc(values.phone()),
                esc(values.description()),
                esc(values.email()),
                rows(rows, csrf)));
  }

  static String owner(Account account, String csrf) {
    return owner(account, csrf, List.<LocationLink>of());
  }

  record LocationLink(String slug, String name) {}

  static String owner(Account account, String csrf, List<LocationLink> locations) {
    String slug = account.companySlug() == null ? "" : account.companySlug();
    StringBuilder switcher = new StringBuilder();
    if (locations != null && locations.size() > 1) {
      switcher.append("<p class=\"switcher\">Location ");
      for (LocationLink location : locations) {
        String label = location.name() == null || location.name().isBlank() ? location.slug() : location.name();
        if (location.slug().equals(slug)) {
          switcher.append("<strong aria-current=\"page\">").append(esc(label)).append("</strong> ");
        } else {
          switcher
              .append("<a href=\"/manage?slug=")
              .append(esc(location.slug()))
              .append("\">")
              .append(esc(label))
              .append("</a> ");
        }
      }
      switcher.append("</p>");
    }
    return layout(
        account.companyName() == null ? "Management" : account.companyName(),
        """
        <header class="bar">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>
            <a href="/analytics">Analytics</a>
            %s
          </nav>
        </header>
        <main class="wrap">
          <section class="card">
            <p class="kicker">Your business</p>
            <h1>%s</h1>
            %s
            <p class="lede">You can change the menu, hours, and the text guests read for this location.</p>
            <div class="links">
              <a class="button" href="/manage/setup?slug=%s">Finish first publication</a>
              <a href="/manage/edit?slug=%s">Edit menu and hours</a>
              <a href="/manage/availability?slug=%s">Sold out</a>
              <a href="/manage/passport?slug=%s">Passport</a>
              <a href="/manage/assist?slug=%s">Requests</a>
              <a href="/manage/handover?slug=%s">Handover</a>
              <a href="/manage/radar?slug=%s">Radar</a>
              <a href="/manage/billing?slug=%s">Billing</a>
              <a href="/manage/account?slug=%s">Account</a>
              <a href="/manage/locations">Compare locations</a>
              <a href="/manage/team?slug=%s">Team</a>
              <a href="/places/%s/">Public page</a>
              <a href="/?brand=%s&amp;entry=menu">Guest card</a>
              <a href="/analytics?company=%s">Analytics</a>
              <a href="/manage/google?slug=%s">Google</a>
              <a href="/manage/reputation?slug=%s">Reputation</a>
              <a href="/manage/knowledge?slug=%s">Knowledge</a>
              <a href="/manage/checklist?slug=%s">Checklist</a>
              <a href="/manage/equipment?slug=%s">Equipment</a>
              <a href="/manage/continuity?slug=%s">Continuity</a>
              <a href="/manage/queue?slug=%s">Queue</a>
              <a href="/manage/suppliers?slug=%s">Suppliers</a>
              <a href="/manage/margins?slug=%s">Margins</a>
              <a href="/manage/pos?slug=%s">Till</a>
              <a href="/manage/discrepancies?slug=%s">Bills</a>
              <a href="/manage/leaks?slug=%s">Leaks</a>
              <a href="/manage/waste?slug=%s">Waste</a>
              <a href="/manage/group?slug=%s">Group</a>
              <a href="/manage/suggestions?slug=%s">Suggestions</a>
              <a href="/manage/promotion?slug=%s">Promotion</a>
              <a href="/manage/roster?slug=%s">Roster</a>
              <a href="/manage/rush?slug=%s">Rush</a>
              <a href="/manage/offer?slug=%s">Offer</a>
              <a href="/manage/network?slug=%s">Discover</a>
              <a href="/manage/bill-check?slug=%s">Bill check</a>
              <a href="/manage/loyalty?slug=%s">Loyalty</a>
              <a href="/manage/response?slug=%s">Response</a>
              <a href="/manage/retention?slug=%s">Retention</a>
              <a href="/manage/review-check?slug=%s">Review check</a>
            </div>
          </section>
        </main>
        """
            .formatted(
                esc(account.companyName() == null ? "Management" : account.companyName()),
                signOut(csrf),
                esc(account.companyName() == null ? "Your business" : account.companyName()),
                switcher.toString(),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug),
                esc(slug)));
  }

  static String responseDesk(String csrf, String slug, SampleMetricStore.Response sample) {
    String body =
        sample.inconclusive()
            ? "<p>" + esc(sample.note()) + "</p>"
            : "<p>Requests "
                + sample.requests()
                + " · acknowledged within three minutes "
                + sample.onTime()
                + " · missed "
                + sample.missed()
                + " · "
                + (sample.meets() ? "meets the 80% bar" : "below the 80% bar")
                + "</p><p>"
                + esc(sample.note())
                + "</p>";
    return layout(
        "Response",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Staffed response demonstration</p>
            <h1>Acknowledgement sample</h1>
            <p class="lede">These rows are a demonstration sample stored in the database. They are not live shift evidence. Missed requests stay in the denominator. Zero traffic is inconclusive.</p>
            %s
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(body, esc(slug)));
  }

  static String retentionDesk(String csrf, String slug, java.util.List<SampleMetricStore.Retention> samples) {
    StringBuilder rows = new StringBuilder();
    for (SampleMetricStore.Retention sample : samples) {
      rows.append("<p>")
          .append(esc(sample.venue()))
          .append(" · handovers ")
          .append(sample.handovers())
          .append(" · acknowledged ")
          .append(sample.acknowledged())
          .append(" (")
          .append(sample.ackPercent())
          .append("%) · renewals ")
          .append(sample.renewals())
          .append(" · support ")
          .append(sample.supportMinutes())
          .append(" minutes · ")
          .append(sample.meets() ? "meets the targets" : "misses the targets")
          .append(" · demonstration sample</p>");
    }
    return layout(
        "Retention",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Retention demonstration</p>
            <h1>Renewal window sample</h1>
            <p class="lede">These rows are demonstration venues stored in the database. They are not paid-renewal evidence. Targets are 85 percent handover acknowledgement, three paid renewals, and under 30 minutes of monthly support.</p>
            %s
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(rows, esc(slug)));
  }

  static String reviewCheckDesk(String csrf, String slug, SampleMetricStore.ReviewRead sample) {
    String body =
        sample == null
            ? "<p>No demonstration review read is stored.</p>"
            : "<p>Listing "
                + esc(sample.listingId())
                + " · sync "
                + esc(sample.syncId())
                + " · "
                + (sample.matched() ? "provider ids match" : "provider ids differ")
                + " · freshness "
                + esc(sample.freshness())
                + " · "
                + (sample.revokedStopped() ? "revoked sync stayed stopped" : "revoked sync did not stop")
                + " · demonstration sample</p>";
    return layout(
        "Review check",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Review read demonstration</p>
            <h1>Provider id sample</h1>
            <p class="lede">This row is a demonstration sample stored in the database. It keeps provider ids and freshness only. It is not a live Google read.</p>
            %s
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(body, esc(slug)));
  }

  static String loyaltyDesk(String csrf, String slug, java.util.List<LoyaltyStore.BreakEven> samples) {
    StringBuilder rows = new StringBuilder();
    if (samples.isEmpty()) rows.append("<p>No demonstration venues are loaded.</p>");
    for (LoyaltyStore.BreakEven sample : samples) {
      rows.append("<p>")
          .append(esc(sample.venue()))
          .append(" · reward ")
          .append(sample.rewardCostCents())
          .append(" cents · margin ")
          .append(sample.marginCents())
          .append(" cents · break-even ")
          .append(sample.visits())
          .append(" visits · demonstration sample</p>");
    }
    return layout(
        "Loyalty",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Loyalty demonstration</p>
            <h1>Break-even visits</h1>
            <p class="lede">These three rows are demonstration venues, not owner interviews. A guest must opt in. A second visit on the same day does not count. The reward unlocks after 5 visits and can be redeemed once.</p>
            <form method="post" action="/manage/loyalty/sample">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Load demonstration sample</button>
            </form>
            %s
            <p><a href="/wallet/%s">Open guest wallet</a> · <a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(esc(csrf), esc(slug), rows, esc(slug), esc(slug)));
  }

  static String loyaltyGuest(String slug, LoyaltyStore.Wallet wallet, String message) {
    String state = message == null || message.isBlank() ? "" : "<p>" + esc(message) + "</p>";
    if (wallet != null) {
      state +=
          "<p>Token <b>"
              + esc(wallet.token())
              + "</b></p><p>Counted visits: "
              + wallet.visits()
              + ".</p><p>"
              + (wallet.redeemed()
                  ? "Reward already redeemed."
                  : wallet.rewardReady() ? "Reward ready." : "Reward not ready.")
              + "</p>";
    }
    return layout(
        "Wallet",
        "<main class=\"wrap\"><section class=\"card\"><p class=\"kicker\">Demonstration wallet</p><h1>Opt-in visits</h1>"
            + state
            + "<form method=\"post\" action=\"/wallet/"
            + esc(slug)
            + "/opt-in\"><button type=\"submit\">Opt in</button></form>"
            + "<form method=\"post\" action=\"/wallet/"
            + esc(slug)
            + "/visit\"><label>Token <input name=\"token\" required></label><button type=\"submit\">Record visit</button></form>"
            + "<form method=\"post\" action=\"/wallet/"
            + esc(slug)
            + "/redeem\"><label>Token <input name=\"token\" required></label><button type=\"submit\">Redeem reward</button></form>"
            + "</section></main>");
  }

  static String billDesk(
      String csrf,
      String slug,
      boolean exposed,
      java.util.List<BillCheckStore.Receipt> receipts,
      java.util.List<BillCheckStore.Dispute> disputes,
      BillCheckStore.Rate rate) {
    StringBuilder rows = new StringBuilder();
    for (BillCheckStore.Receipt receipt : receipts) {
      rows.append("<p>")
          .append(esc(receipt.code()))
          .append(" · ")
          .append(esc(receipt.item()))
          .append(" · charged ")
          .append(receipt.chargedCents())
          .append(" · published ")
          .append(receipt.publishedCents())
          .append(receipt.flagged() ? " · flagged" : " · match")
          .append(receipt.corrected() ? " · corrected" : "")
          .append(receipt.sample() ? " · demonstration sample" : "")
          .append("</p>");
    }
    StringBuilder disputeRows = new StringBuilder();
    for (BillCheckStore.Dispute dispute : disputes) {
      disputeRows
          .append("<p>")
          .append(esc(dispute.code()))
          .append(" · ")
          .append(esc(dispute.note()))
          .append(" · ")
          .append(esc(dispute.status()))
          .append("</p>");
    }
    String rateText =
        !rate.known()
            ? "False-positive rate is unknown until a receipt is flagged."
            : "False-positive rate: "
                + String.format(java.util.Locale.ROOT, "%.0f", rate.rate() * 100)
                + "%. Demonstration limit: 10%."
                + (rate.rate() > BillCheckStore.MAX_FALSE_POSITIVE
                    ? " Stop exposing comparisons."
                    : "");
    return layout(
        "Bill check",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Guest bill check demonstration</p>
            <h1>Receipt comparison</h1>
            <p class="lede">Comparison stays hidden until you enable it. Sample receipts are not live till data. A corrected flag counts as a false positive.</p>
            <p>Comparison is %s.</p>
            <p>%s</p>
            <form method="post" action="/manage/bill-check/sample">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Load demonstration sample</button>
            </form>
            <form method="post" action="/manage/bill-check/expose">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit" name="exposed" value="1">Enable comparison</button>
              <button type="submit" name="exposed" value="0">Hide comparison</button>
            </form>
            %s
            %s
            <form method="post" action="/manage/bill-check/correct">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Receipt code <input name="code" required></label>
              <button type="submit">Mark corrected</button>
            </form>
            <p><a href="/bill/%s">Open guest check</a> · <a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                exposed ? "enabled" : "hidden",
                esc(rateText),
                esc(csrf),
                esc(slug),
                esc(csrf),
                esc(slug),
                rows,
                disputeRows,
                esc(csrf),
                esc(slug),
                esc(slug),
                esc(slug)));
  }

  static String billGuest(String slug, BillCheckStore.Receipt receipt, String message) {
    String result = message == null || message.isBlank() ? "" : "<p>" + esc(message) + "</p>";
    if (receipt != null) {
      result +=
          "<p>"
              + esc(receipt.item())
              + ": charged "
              + receipt.chargedCents()
              + " cents, published "
              + receipt.publishedCents()
              + " cents.</p>";
    }
    return layout(
        "Bill check",
        "<main class=\"wrap\"><section class=\"card\"><p class=\"kicker\">Demonstration check</p><h1>Check a receipt</h1>"
            + result
            + "<form method=\"post\" action=\"/bill/"
            + esc(slug)
            + "\"><label>Receipt code <input name=\"code\" required></label><button type=\"submit\">Compare</button></form>"
            + "<form method=\"post\" action=\"/bill/"
            + esc(slug)
            + "/dispute\"><label>Receipt code <input name=\"code\" required></label><label>What looks wrong <input name=\"note\" required></label><button type=\"submit\">Ask for a correction</button></form>"
            + "</section></main>");
  }

  static String networkDesk(String csrf, String slug, NetworkStore.Listing listing) {
    String state =
        listing == null
            ? "<p>This location is not listed.</p>"
            : "<p>"
                + esc(listing.publicName())
                + (listing.optedIn() ? " is listed." : " is not listed.")
                + (listing.sample() ? " Demonstration sample." : "")
                + "</p>";
    return layout(
        "Discover",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Local discovery demonstration</p>
            <h1>Opt in to the public list</h1>
            <p class="lede">A venue appears only after it opts in. The list shows a public name and the place page. No shared visitor id is stored, and tracking is not pooled across venues.</p>
            %s
            <form method="post" action="/manage/network/sample">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Load demonstration sample</button>
            </form>
            <form method="post" action="/manage/network">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Public name <input name="name" required></label>
              <button type="submit" name="opt" value="in">Opt in</button>
              <button type="submit" name="opt" value="out">Opt out</button>
            </form>
            <p><a href="/discover">Open discovery</a> · <a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(state, esc(csrf), esc(slug), esc(csrf), esc(slug), esc(slug)));
  }

  static String discoverGuest(java.util.List<NetworkStore.Listing> listings) {
    StringBuilder rows = new StringBuilder();
    if (listings.isEmpty()) rows.append("<p>No venue has opted in.</p>");
    for (NetworkStore.Listing listing : listings) {
      rows.append("<p><a href=\"/places/")
          .append(esc(listing.slug()))
          .append("/\">")
          .append(esc(listing.publicName()))
          .append("</a>");
      if (listing.sample()) rows.append(" · demonstration sample");
      rows.append("</p>");
    }
    return layout(
        "Discover",
        "<main class=\"wrap\"><section class=\"card\"><p class=\"kicker\">Demonstration list</p><h1>Opted-in places</h1><p>This list uses public names only. It does not follow a visitor across venues.</p>"
            + rows
            + "</section></main>");
  }

  static String offerDesk(String csrf, String slug, OfferStore.Offer offer, Integer marginCents) {
    String state =
        offer == null
            ? "<p>No offer is saved.</p>"
            : "<p>"
                + esc(offer.title())
                + (offer.sample() ? " · demonstration sample" : "")
                + " · safety "
                + (offer.safetyReviewed() ? "reviewed" : "not reviewed")
                + " · "
                + (offer.cancelled() ? "cancelled" : "open")
                + "</p><p>Claims: "
                + offer.claims()
                + ". Cancellations: "
                + offer.cancellations()
                + ". Estimated margin: "
                + (marginCents == null ? "unknown" : marginCents + " cents")
                + ".</p>";
    return layout(
        "Offer",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Single-venue surplus demonstration</p>
            <h1>One surplus offer</h1>
            <p class="lede">This is a demonstration for one location. It is not a public marketplace. The guest page stays hidden until food safety is reviewed. Margin is an estimate, not paid revenue.</p>
            %s
            <form method="post" action="/manage/offer/sample">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Load demonstration sample</button>
            </form>
            <form method="post" action="/manage/offer/review">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Record food-safety review</button>
            </form>
            <form method="post" action="/manage/offer/cancel-claim">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Record a cancelled claim</button>
            </form>
            <form method="post" action="/manage/offer/cancel">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Cancel offer</button>
            </form>
            <p><a href="/offer/%s">Open guest offer</a> · <a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                state,
                esc(csrf),
                esc(slug),
                esc(csrf),
                esc(slug),
                esc(csrf),
                esc(slug),
                esc(csrf),
                esc(slug),
                esc(slug),
                esc(slug)));
  }

  static String offerGuest(String slug, OfferStore.Offer offer) {
    if (offer == null) {
      return layout(
          "Offer",
          "<main class=\"wrap\"><section class=\"card\"><h1>No offer is open</h1><p>This location has no surplus offer.</p></section></main>");
    }
    return layout(
        offer.title(),
        "<main class=\"wrap\"><section class=\"card\"><p class=\"kicker\">Demonstration offer</p><h1>"
            + esc(offer.title())
            + "</h1><p>Sample price: "
            + offer.priceCents()
            + " cents. This is one venue only.</p><form method=\"post\" action=\"/offer/"
            + esc(slug)
            + "/claim\"><button type=\"submit\">Claim this offer</button></form></section></main>");
  }

  static String rushDesk(String csrf, String slug, RushStore.Result result, int rows) {
    String errors =
        result.ready()
            ? "<p>Weekday baseline holdout error: "
                + String.format(java.util.Locale.ROOT, "%.2f", result.baselineError())
                + ". Hour-model holdout error: "
                + String.format(java.util.Locale.ROOT, "%.2f", result.modelError())
                + ".</p>"
            : "";
    return layout(
        "Rush",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Rush predictor demonstration</p>
            <h1>Holdout check</h1>
            <p class="lede">This page uses a labeled demonstration sample, not a live till. If the weekday baseline wins, no forecast is shown.</p>
            <form method="post" action="/manage/rush/sample">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Load demonstration sample</button>
            </form>
            <p>Sample rows: %s.</p>
            %s
            <p>%s</p>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(esc(csrf), esc(slug), rows, errors, esc(result.note()), esc(slug)));
  }

  static String rosterDesk(
      String csrf, String slug, java.util.List<RosterStore.Shift> shifts, java.util.List<RosterStore.Swap> swaps) {
    StringBuilder rows = new StringBuilder();
    if (shifts.isEmpty()) rows.append("<p>No shifts are saved.</p>");
    for (RosterStore.Shift shift : shifts) {
      rows.append("<p>")
          .append(esc(shift.day()))
          .append(" ")
          .append(shift.startHour())
          .append(":00–")
          .append(shift.endHour())
          .append(":00 · ")
          .append(esc(shift.staff()))
          .append(shift.sample() ? " · demonstration sample" : "")
          .append(" · #")
          .append(shift.id())
          .append("</p>");
    }
    StringBuilder swapRows = new StringBuilder();
    for (RosterStore.Swap swap : swaps) {
      swapRows
          .append("<p>Swap #")
          .append(swap.id())
          .append(" for shift #")
          .append(swap.shiftId())
          .append(" to ")
          .append(esc(swap.replacement()))
          .append(" · ")
          .append(esc(swap.status()))
          .append("</p>");
    }
    return layout(
        "Roster",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Staff scheduling demonstration</p>
            <h1>Shifts and swaps</h1>
            <p class="lede">This page is a demonstration. Sample shifts are not pilot evidence. Payroll and HR stay outside.</p>
            <form method="post" action="/manage/roster/sample">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Load demonstration sample</button>
            </form>
            %s
            <form method="post" action="/manage/roster/swap">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Shift number <input name="shift" required></label>
              <label>Replacement <input name="replacement" required></label>
              <button type="submit">Request swap</button>
            </form>
            %s
            <form method="post" action="/manage/roster/approve">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Swap number <input name="swap" required></label>
              <button type="submit">Approve swap</button>
            </form>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                esc(csrf),
                esc(slug),
                rows,
                esc(csrf),
                esc(slug),
                swapRows,
                esc(csrf),
                esc(slug),
                esc(slug)));
  }

  static String margins(
      String csrf,
      String slug,
      List<RecipeStore.Line> lines,
      List<RecipeStore.Estimate> estimates) {
    StringBuilder drafts = new StringBuilder();
    java.util.LinkedHashSet<String> draftDishes = new java.util.LinkedHashSet<>();
    for (RecipeStore.Line line : lines) {
      drafts
          .append("<li>")
          .append(esc(line.dishName()))
          .append(" · ")
          .append(esc(line.ingredient()))
          .append(" ")
          .append(esc(line.quantity()))
          .append(" ")
          .append(esc(line.unit()))
          .append(" · ")
          .append(esc(line.status()))
          .append("</li>");
      if ("draft".equals(line.status())) draftDishes.add(line.dishId());
    }
    if (drafts.isEmpty()) drafts.append("<li>No recipe lines yet.</li>");
    StringBuilder approve = new StringBuilder();
    for (String dish : draftDishes) {
      approve
          .append("<form method=\"post\" action=\"/manage/margins/approve\"><input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(slug))
          .append("\"><input type=\"hidden\" name=\"dish\" value=\"")
          .append(esc(dish))
          .append("\"><button type=\"submit\">Approve ")
          .append(esc(dish))
          .append("</button></form>");
    }
    StringBuilder shown = new StringBuilder();
    for (RecipeStore.Estimate estimate : estimates) {
      shown.append("<li>").append(esc(estimate.dishName())).append(" · ").append(esc(estimate.menuPrice()));
      if (estimate.known()) {
        shown
            .append(" · margin ")
            .append(esc(estimate.margin()))
            .append(" · ")
            .append(esc(estimate.label()));
      } else {
        shown.append(" · ").append(esc(estimate.label()));
      }
      shown.append("</li>");
    }
    if (shown.isEmpty()) shown.append("<li>No approved recipe yet.</li>");
    return layout(
        "Margins",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Recipe margins</p>
            <h1>Estimate a margin</h1>
            <p class="lede">An approved recipe uses confirmed supplier costs and the published menu price. A missing cost hides the margin.</p>
            <form method="post" action="/manage/margins">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Dish id <input name="dish" required></label>
              <label>Ingredient <input name="ingredient" required></label>
              <label>Quantity <input name="quantity" required></label>
              <label>Unit <input name="unit" placeholder="g" required></label>
              <button type="submit">Save recipe line</button>
            </form>
            %s
            <h2>Recipe lines</h2>
            <ul>%s</ul>
            <h2>Estimates</h2>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(esc(csrf), esc(slug), approve, drafts, shown, esc(slug)));
  }

  static String suppliers(
      String csrf, String slug, List<SupplierStore.Line> confirmed, List<SupplierStore.Line> pending, String notice) {
    StringBuilder compared = new StringBuilder();
    for (SupplierStore.Line line : confirmed) {
      compared
          .append("<li>")
          .append(esc(line.item()))
          .append(" · ")
          .append(esc(line.unitPrice()))
          .append(" per ")
          .append(esc(line.baseUnit()))
          .append(" · ")
          .append(sourceLink(line.source()))
          .append("</li>");
    }
    if (compared.isEmpty()) compared.append("<li>No confirmed lines yet.</li>");
    StringBuilder waiting = new StringBuilder();
    for (SupplierStore.Line line : pending) {
      waiting
          .append("<li>")
          .append(esc(line.item()))
          .append(" · ")
          .append(esc(line.quantity()))
          .append(" ")
          .append(esc(line.unit()))
          .append(" · needs a unit")
          .append("<form method=\"post\" action=\"/manage/suppliers/confirm\">")
          .append("<input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(slug))
          .append("\"><input type=\"hidden\" name=\"id\" value=\"")
          .append(line.id())
          .append("\"><label>Unit <input name=\"unit\" placeholder=\"kg\" required></label>")
          .append("<button type=\"submit\">Confirm unit</button></form></li>");
    }
    if (waiting.isEmpty()) waiting.append("<li>No ambiguous lines.</li>");
    String message = notice == null || notice.isBlank() ? "" : "<p class=\"lede\">" + esc(notice) + "</p>";
    return layout(
        "Suppliers",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Supplier prices</p>
            <h1>Compare a reviewed sample</h1>
            <p class="lede">Each line is item, quantity, unit, amount, and source. Grams compare with kilograms. Millilitres compare with litres.</p>
            %s
            <form method="post" action="/manage/suppliers/import">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Sample <textarea name="sample" rows="6" placeholder="Flour,1,kg,2.00,https://supplier.example/flour"></textarea></label>
              <button type="submit">Import sample</button>
            </form>
            <h2>Comparison</h2>
            <ul>%s</ul>
            <h2>Needs confirmation</h2>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(message, esc(csrf), esc(slug), compared, waiting, esc(slug)));
  }

  static String promotionDesk(
      String csrf, String slug, PromotionStore.Campaign campaign, PromotionStore.Counts counts) {
    String current =
        campaign == null
            ? "<p>No campaign is saved.</p>"
            : "<p>"
                + esc(campaign.title())
                + " · "
                + esc(campaign.offer())
                + " · ends "
                + esc(java.time.Instant.ofEpochMilli(campaign.endsAt()).toString())
                + "</p>";
    return layout(
        "Promotion",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Scheduled promotion</p>
            <h1>One time-limited offer</h1>
            <p class="lede">After the end time, the promotion route returns to the fallback page. Actions and verified redemptions stay separate.</p>
            %s
            <p>Actions: %s. Verified redemptions: %s.</p>
            <form method="post" action="/manage/promotion">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Title <input name="title" required></label>
              <label>Offer <input name="offer" required></label>
              <label>Ends <input name="ends" placeholder="2026-12-31T18:00:00Z" required></label>
              <label>Fallback <input name="fallback" value="/?brand=%s&amp;entry=menu"></label>
              <label>Campaign <input name="campaign"></label>
              <button type="submit">Save campaign</button>
            </form>
            <form method="post" action="/manage/promotion/redeem">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Guest code <input name="code" required></label>
              <button type="submit">Verify redemption</button>
            </form>
            <p><a href="/promo/%s">Open promotion</a> · <a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                current,
                counts.actions(),
                counts.redemptions(),
                esc(csrf),
                esc(slug),
                esc(slug),
                esc(csrf),
                esc(slug),
                esc(slug),
                esc(slug)));
  }

  static String promotionGuest(PromotionStore.Campaign campaign, String code) {
    return layout(
        campaign.title(),
        "<main class=\"wrap\"><section class=\"card\"><p class=\"kicker\">"
            + esc(campaign.campaign())
            + "</p><h1>"
            + esc(campaign.title())
            + "</h1><p>"
            + esc(campaign.offer())
            + "</p><p>Show this code to staff: <b>"
            + esc(code)
            + "</b></p></section></main>");
  }

  static String groupDesk(String csrf, String slug, String link) {
    String shown = link == null || link.isBlank() ? "" : "<p>Share <a href=\"" + esc(link) + "\">" + esc(link) + "</a></p>";
    return layout(
        "Group",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Group shortlist</p>
            <h1>Open a shared vote</h1>
            <p class="lede">The link expires after 4 hours. Guests vote for one dish. Dietary notes stay on their device.</p>
            %s
            <form method="post" action="/manage/group">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Open link</button>
            </form>
            <form method="post" action="/manage/group/revoke">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Token <input name="token" required></label>
              <button type="submit">Revoke link</button>
            </form>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(shown, esc(csrf), esc(slug), esc(csrf), esc(slug), esc(slug)));
  }

  static String groupGuest(String token, List<GroupStore.Vote> votes, List<BrandProfile.Dish> dishes) {
    java.util.Map<String, String> names = new java.util.LinkedHashMap<>();
    if (dishes != null) {
      for (BrandProfile.Dish dish : dishes) {
        if (dish.id() != null && dish.name() != null && !dish.name().isBlank()) names.put(dish.id(), dish.name());
      }
    }
    StringBuilder rows = new StringBuilder();
    for (GroupStore.Vote vote : votes) {
      String label = names.getOrDefault(vote.dishId(), vote.dishId());
      rows.append("<li>").append(esc(label)).append(" · ").append(vote.votes()).append("</li>");
    }
    if (rows.isEmpty()) rows.append("<li>No votes yet.</li>");
    StringBuilder choices = new StringBuilder();
    if (dishes != null) {
      for (BrandProfile.Dish dish : dishes) {
        if (dish.id() == null || dish.id().isBlank()) continue;
        choices
            .append("<option value=\"")
            .append(esc(dish.id()))
            .append("\">")
            .append(esc(dish.name() == null || dish.name().isBlank() ? dish.id() : dish.name()))
            .append("</option>");
      }
    }
    String picker =
        choices.isEmpty()
            ? "<label>Dish id <input name=\"dish\" required></label>"
            : "<label>Dish <select name=\"dish\" required>" + choices + "</select></label>";
    return layout(
        "Group vote",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Group shortlist</p>
            <h1>Vote for one dish</h1>
            <p class="lede">Your vote is anonymous. A second vote replaces the first. Dietary notes stay on this device and are not sent.</p>
            <form method="post" action="/group/%s" id="group-vote">
              <input type="hidden" name="voter" id="group-voter">
              %s
              <button type="submit">Join and vote</button>
            </form>
            <ul>%s</ul>
          </section>
        </main>
        """
            .formatted(esc(token), picker, rows),
        "<script src=\"/js/group-vote.js?v=1\"></script>");
  }

  static String waste(String csrf, String slug, List<WasteStore.Entry> entries, String notice) {
    StringBuilder rows = new StringBuilder();
    for (WasteStore.Entry entry : entries) {
      rows.append("<li>")
          .append(esc(entry.action()))
          .append(" · ")
          .append(esc(entry.ingredient()))
          .append(" · ")
          .append(esc(entry.quantity()))
          .append(" ")
          .append(esc(entry.unit()));
      if (!entry.saved().isBlank()) {
        rows.append(" · estimated savings ").append(esc(entry.saved()));
      }
      rows.append("</li>");
    }
    if (rows.isEmpty()) rows.append("<li>No waste entries yet.</li>");
    String message = notice == null || notice.isBlank() ? "" : "<p class=\"lede\">" + esc(notice) + "</p>";
    return layout(
        "Waste",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Waste log</p>
            <h1>Record surplus and recovery</h1>
            <p class="lede">Recovery and disposal cannot exceed the logged surplus. Estimated savings stay separate from paid revenue.</p>
            %s
            <form method="post" action="/manage/waste">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Ingredient <input name="ingredient" required></label>
              <label>Quantity <input name="quantity" required></label>
              <label>Unit <input name="unit" placeholder="g" required></label>
              <label>Action
                <select name="action">
                  <option value="surplus">Surplus</option>
                  <option value="disposal">Disposal</option>
                  <option value="recovery">Recovery</option>
                </select>
              </label>
              <button type="submit">Save entry</button>
            </form>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(message, esc(csrf), esc(slug), rows, esc(slug)));
  }

  static String leaks(String slug, List<ProfitLeak.ExceptionRow> rows) {
    StringBuilder list = new StringBuilder();
    for (ProfitLeak.ExceptionRow row : rows) {
      list.append("<li>")
          .append(esc(row.kind()))
          .append(" · <a href=\"")
          .append(esc(row.href()))
          .append("\">")
          .append(esc(row.record()))
          .append("</a> · ")
          .append(esc(row.detail()))
          .append("</li>");
    }
    if (list.isEmpty()) list.append("<li>No profit exceptions.</li>");
    return layout(
        "Leaks",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Profit exceptions</p>
            <h1>Review linked exceptions</h1>
            <p class="lede">Each row links to a receipt or a margin record. Missing data hides the alert. This page does not score staff.</p>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(list, esc(slug)));
  }

  static String discrepancies(String slug, List<DiscrepancyCheck.Flag> flags) {
    StringBuilder rows = new StringBuilder();
    for (DiscrepancyCheck.Flag flag : flags) {
      rows.append("<li>")
          .append(esc(flag.receiptId()))
          .append(" · ")
          .append(esc(flag.itemId()))
          .append(" · charged ")
          .append(esc(flag.charged()))
          .append(" · published ")
          .append(esc(flag.expected()))
          .append(" · ")
          .append(esc(flag.reason()))
          .append("</li>");
    }
    if (rows.isEmpty()) rows.append("<li>No known price mismatches.</li>");
    return layout(
        "Bills",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Menu and bills</p>
            <h1>Review price mismatches</h1>
            <p class="lede">A sale is compared with the published menu price. An authorized discount is left out. This page does not change a price and does not name a person.</p>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(rows, esc(slug)));
  }

  static String pos(
      String csrf, String slug, List<PosStore.Receipt> mapped, List<PosStore.Receipt> unsupported, String notice) {
    StringBuilder rows = new StringBuilder();
    for (PosStore.Receipt receipt : mapped) {
      rows.append("<li>")
          .append(esc(receipt.receiptId()))
          .append(" · ")
          .append(esc(receipt.itemId()))
          .append(" · ")
          .append(esc(receipt.kind()))
          .append(" · ")
          .append(esc(receipt.amount()))
          .append(" · discount ")
          .append(esc(receipt.discount()))
          .append(" · refund ")
          .append(esc(receipt.refund()))
          .append(" · ")
          .append(esc(receipt.occurredAt()))
          .append("</li>");
    }
    if (rows.isEmpty()) rows.append("<li>No mapped receipts yet.</li>");
    StringBuilder review = new StringBuilder();
    for (PosStore.Receipt receipt : unsupported) {
      review.append("<li>").append(esc(receipt.raw())).append(" · needs review</li>");
    }
    if (review.isEmpty()) review.append("<li>No unsupported rows.</li>");
    String message = notice == null || notice.isBlank() ? "" : "<p class=\"lede\">" + esc(notice) + "</p>";
    return layout(
        "Till",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">POS sandbox</p>
            <h1>Import till receipts</h1>
            <p class="lede">Each line is receipt, time, item, quantity, amount, kind, discount, and refund. A replay stores each receipt once. This page does not change the menu.</p>
            %s
            <form method="post" action="/manage/pos/import">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Sample <textarea name="sample" rows="6" placeholder="R-100,2026-12-22T12:00:00Z,espresso,1,2.60,sale,0,0"></textarea></label>
              <button type="submit">Import receipts</button>
            </form>
            <h2>Mapped receipts</h2>
            <ul>%s</ul>
            <h2>Needs review</h2>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(message, esc(csrf), esc(slug), rows, review, esc(slug)));
  }

  private static String sourceLink(String source) {
    String value = source == null ? "" : source.trim();
    if (value.startsWith("https://") || value.startsWith("http://")) {
      return "<a href=\"" + esc(value) + "\">" + esc(value) + "</a>";
    }
    return esc(value);
  }

  static String queueJoin(String slug) {
    return layout(
        "Queue",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Waiting queue</p>
            <h1>Join the queue</h1>
            <p class="lede">This token is anonymous. You will see only your own position.</p>
            <form method="post" action="/queue/%s/join">
              <button type="submit">Join</button>
            </form>
          </section>
        </main>
        """
            .formatted(esc(slug)));
  }

  static String queueGuest(String slug, QueueStore.View view) {
    String detail;
    if (view == null) {
      detail = "<p>This token is not in the queue.</p>";
    } else if ("waiting".equals(view.state())) {
      detail =
          "<p>Your position is "
              + view.position()
              + ".</p><p>Estimated window: about "
              + view.waitMinutes()
              + " minutes.</p>"
              + "<form method=\"post\" action=\"/queue/"
              + esc(slug)
              + "/"
              + esc(view.token())
              + "/cancel\"><button type=\"submit\">Cancel</button></form>";
    } else {
      String ending =
          "served".equals(view.state())
              ? "This token expired after service."
              : "This token was cancelled.";
      detail = "<p>" + ending + "</p>";
    }
    return layout(
        "Queue",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Waiting queue</p>
            <h1>Your place</h1>
            %s
          </section>
        </main>
        """
            .formatted(detail));
  }

  static String queueStaff(String csrf, String slug, List<QueueStore.Ticket> waiting) {
    StringBuilder rows = new StringBuilder();
    for (QueueStore.Ticket ticket : waiting) {
      rows.append("<li>")
          .append(esc(ticket.token()))
          .append("<form method=\"post\" action=\"/manage/queue/serve\"><input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(slug))
          .append("\"><input type=\"hidden\" name=\"token\" value=\"")
          .append(esc(ticket.token()))
          .append("\"><button type=\"submit\">Serve</button></form></li>");
    }
    if (rows.isEmpty()) rows.append("<li>No one is waiting.</li>");
    return layout(
        "Queue",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Waiting queue</p>
            <h1>Serve the queue</h1>
            <p class="lede">Serving a token expires it. Guests see only their own position.</p>
            <p><a href="/queue/%s">Guest join page</a></p>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(esc(slug), rows, esc(slug)));
  }

  static String continuity(
      String csrf,
      String slug,
      List<ContinuityStore.Procedure> procedures,
      boolean editor,
      boolean outage,
      java.util.function.LongPredicate acknowledged) {
    StringBuilder rows = new StringBuilder();
    for (ContinuityStore.Procedure procedure : procedures) {
      rows.append("<li><b>")
          .append(esc(procedure.title()))
          .append("</b><p>")
          .append(esc(procedure.body()))
          .append("</p><p>Fallback: ")
          .append(esc(procedure.fallback()))
          .append(" · ")
          .append(esc(procedure.audience()))
          .append(" · ")
          .append(esc(procedure.status()))
          .append(" · version ")
          .append(procedure.version())
          .append("</p>");
      if (editor && "draft".equals(procedure.status())) {
        rows.append("<form method=\"post\" action=\"/manage/continuity/approve\"><input type=\"hidden\" name=\"csrf\" value=\"")
            .append(esc(csrf))
            .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
            .append(esc(slug))
            .append("\"><input type=\"hidden\" name=\"id\" value=\"")
            .append(procedure.id())
            .append("\"><button type=\"submit\">Approve</button></form>");
      }
      if ("approved".equals(procedure.status())) {
        if (acknowledged.test(procedure.id())) {
          rows.append("<p>Acknowledged</p>");
        } else {
          rows.append("<form method=\"post\" action=\"/manage/continuity/ack\"><input type=\"hidden\" name=\"csrf\" value=\"")
              .append(esc(csrf))
              .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
              .append(esc(slug))
              .append("\"><input type=\"hidden\" name=\"id\" value=\"")
              .append(procedure.id())
              .append("\">");
          if (outage) rows.append("<input type=\"hidden\" name=\"outage\" value=\"1\">");
          rows.append("<button type=\"submit\">Acknowledge</button></form>");
        }
      }
      rows.append("</li>");
    }
    if (rows.isEmpty()) rows.append("<li>No approved procedure.</li>");
    String form =
        editor && !outage
            ? """
              <form method="post" action="/manage/continuity">
                <input type="hidden" name="csrf" value="%s">
                <input type="hidden" name="slug" value="%s">
                <label>Title <input name="title" required maxlength="120"></label>
                <label>Procedure <textarea name="body" required maxlength="1000"></textarea></label>
                <label>Fallback contact <input name="fallback" required maxlength="160"></label>
                <label>Role
                  <select name="audience">
                    <option value="staff">Staff</option>
                    <option value="manager">Manager</option>
                    <option value="owner">Owner</option>
                  </select>
                </label>
                <button type="submit">Save draft</button>
              </form>
              """
                .formatted(esc(csrf), esc(slug))
            : "";
    return layout(
        "Continuity",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Business continuity</p>
            <h1>Incident procedures</h1>
            <p class="lede">%s</p>
            %s
            <ul>%s</ul>
            <p><a href="/manage/continuity?slug=%s&amp;outage=1">Simulated outage</a></p>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                outage
                    ? "Simulated outage. Only the approved version is shown."
                    : "Drafts stay hidden until approved. Each role sees the procedure written for that role.",
                form,
                rows,
                esc(slug),
                esc(slug)));
  }

  static String publicEquipment() {
    return layout(
        "Equipment",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Equipment</p>
            <h1>Sign in to continue</h1>
            <p class="lede">This scan does not show equipment records.</p>
            <p><a href="/manage">Staff sign in</a></p>
          </section>
        </main>
        """);
  }

  static String equipment(
      String csrf, String slug, List<EquipmentStore.Label> labels, List<EquipmentStore.Incident> incidents, String token) {
    StringBuilder labelRows = new StringBuilder();
    for (EquipmentStore.Label label : labels) {
      labelRows
          .append("<li>")
          .append(esc(label.name()))
          .append(" · <a href=\"/equipment/")
          .append(esc(label.token()))
          .append("\">Scan link</a></li>");
    }
    if (labelRows.isEmpty()) labelRows.append("<li>No equipment labels.</li>");
    StringBuilder incidentRows = new StringBuilder();
    for (EquipmentStore.Incident incident : incidents) {
      incidentRows
          .append("<li>")
          .append(esc(incident.note()))
          .append(" · due ")
          .append(esc(java.time.Instant.ofEpochMilli(incident.dueAt()).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()))
          .append(incident.resolved() ? " · resolved" : " · open");
      if (!incident.resolved()) {
        incidentRows
            .append("<form method=\"post\" action=\"/manage/equipment/resolve\"><input type=\"hidden\" name=\"csrf\" value=\"")
            .append(esc(csrf))
            .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
            .append(esc(slug))
            .append("\"><input type=\"hidden\" name=\"incidentId\" value=\"")
            .append(incident.id())
            .append("\"><button type=\"submit\">Resolve</button></form>");
      }
      incidentRows.append("</li>");
    }
    if (incidentRows.isEmpty()) incidentRows.append("<li>No incidents.</li>");
    String report =
        token == null || token.isBlank()
            ? ""
            : """
              <form method="post" action="/manage/equipment/report">
                <input type="hidden" name="csrf" value="%s">
                <input type="hidden" name="slug" value="%s">
                <input type="hidden" name="token" value="%s">
                <label>Fault <input name="note" required maxlength="280"></label>
                <label>Due <input name="due" type="date" required></label>
                <button type="submit">Report fault</button>
              </form>
              """
                .formatted(esc(csrf), esc(slug), esc(token));
    return layout(
        "Equipment",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Equipment guardian</p>
            <h1>Fault reports</h1>
            <p class="lede">A public scan shows no records. A staff report creates one open incident with a due date.</p>
            <form method="post" action="/manage/equipment/label">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Equipment name <input name="name" required maxlength="80"></label>
              <button type="submit">Create label</button>
            </form>
            <ul>%s</ul>
            %s
            <h2>History</h2>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(esc(csrf), esc(slug), labelRows, report, incidentRows, esc(slug)));
  }

  static String checklist(String csrf, Company company, ChecklistStore.Checklist list) {
    StringBuilder rows = new StringBuilder();
    for (ChecklistStore.Task task : list.tasks()) {
      rows.append("<li>")
          .append(esc(task.label()))
          .append(task.carried() ? " · carried over" : "")
          .append(task.done() ? " · done" : "");
      if (!task.done()) {
        rows.append("<form method=\"post\" action=\"/manage/checklist/done\"><input type=\"hidden\" name=\"csrf\" value=\"")
            .append(esc(csrf))
            .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
            .append(esc(company.slug()))
            .append("\"><input type=\"hidden\" name=\"taskId\" value=\"")
            .append(task.id())
            .append("\"><button type=\"submit\">Mark done</button></form>");
      }
      rows.append("</li>");
    }
    return layout(
        "Checklist",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Shift checklist</p>
            <h1>%s</h1>
            <p class="lede">%s · %s. A retry keeps this same list. An unfinished task carries to the next shift once.</p>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                esc(company.name()),
                esc(list.localDate()),
                esc(list.shift()),
                rows,
                esc(company.slug())));
  }

  static String knowledge(String csrf, String slug, List<KnowledgeStore.Card> cards, boolean editor, String error) {
    StringBuilder rows = new StringBuilder();
    for (KnowledgeStore.Card card : cards) {
      rows.append("<li><b>")
          .append(esc(card.question()))
          .append("</b><p>")
          .append(esc(card.answer()))
          .append("</p><p>Source: ")
          .append(esc(card.source()))
          .append(" · ")
          .append(esc(card.status()))
          .append(" · version ")
          .append(card.version())
          .append("</p>");
      if (editor && "draft".equals(card.status())) {
        rows.append("<form method=\"post\" action=\"/manage/knowledge/approve\"><input type=\"hidden\" name=\"csrf\" value=\"")
            .append(esc(csrf))
            .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
            .append(esc(slug))
            .append("\"><input type=\"hidden\" name=\"id\" value=\"")
            .append(card.id())
            .append("\"><button type=\"submit\">Approve</button></form>");
      }
      rows.append("</li>");
    }
    if (rows.isEmpty()) rows.append("<li>No approved answers.</li>");
    String form =
        editor
            ? """
              <form method="post" action="/manage/knowledge">
                <input type="hidden" name="csrf" value="%s">
                <input type="hidden" name="slug" value="%s">
                <label>Question <input name="question" required maxlength="240"></label>
                <label>Answer <textarea name="answer" required maxlength="1000"></textarea></label>
                <label>Source <input name="source" required maxlength="160"></label>
                <label>Expires <input name="expires" type="date" required></label>
                <button type="submit">Save draft</button>
              </form>
              """
                .formatted(esc(csrf), esc(slug))
            : "";
    return layout(
        "Knowledge",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Staff knowledge</p>
            <h1>Approved answers</h1>
            <p class="lede">Drafts and expired answers stay hidden from staff.</p>
            %s
            <ul>%s</ul>
            %s
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                error == null || error.isBlank() ? "" : "<p class=\"error\">" + esc(error) + "</p>",
                rows,
                form,
                esc(slug)));
  }

  static String reputation(
      String csrf, String slug, String sample, List<String> alerts, List<Map<String, String>> reviews) {
    StringBuilder rows = new StringBuilder();
    for (Map<String, String> review : reviews) {
      rows.append("<li>")
          .append(esc(review.get("name")))
          .append(" · ")
          .append(esc(review.get("stars")))
          .append(" stars<form method=\"post\" action=\"/manage/reputation/draft\">")
          .append("<input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(slug))
          .append("\"><input type=\"hidden\" name=\"reviewId\" value=\"")
          .append(esc(review.get("id")))
          .append("\"><label>Private draft <textarea name=\"body\" maxlength=\"2000\">")
          .append(esc(review.get("draft")))
          .append("</textarea></label><button type=\"submit\">Save draft</button></form>")
          .append("<form method=\"post\" action=\"/manage/reputation/approve\"><input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(slug))
          .append("\"><input type=\"hidden\" name=\"reviewId\" value=\"")
          .append(esc(review.get("id")))
          .append("\"><button type=\"submit\">Approve exact draft</button></form>")
          .append("<form method=\"post\" action=\"/manage/reputation/send\"><input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(slug))
          .append("\"><input type=\"hidden\" name=\"reviewId\" value=\"")
          .append(esc(review.get("id")))
          .append("\"><button type=\"submit\">Send approved reply</button></form></li>");
    }
    if (rows.isEmpty()) rows.append("<li>No reviews yet.</li>");
    StringBuilder alertRows = new StringBuilder();
    for (String alert : alerts) {
      alertRows.append("<li>New review ").append(esc(alert)).append("</li>");
    }
    if (alertRows.isEmpty()) alertRows.append("<li>No new-review alerts.</li>");
    return layout(
        "Reputation",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Reputation radar</p>
            <h1>Reviews for this location</h1>
            <p class="lede">%s Drafts stay private. Every guest keeps the same public review option.</p>
            <h2>Alerts</h2>
            <ul>%s</ul>
            <h2>Reviews</h2>
            <ul>%s</ul>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(esc(sample), alertRows, rows, esc(slug)));
  }

  static String google(String csrf, String slug, Map<String, Object> status, String error) {
    boolean connected = Boolean.TRUE.equals(status.get("connected"));
    String state = connected ? "Connected" : Boolean.TRUE.equals(status.get("revoked")) ? "Revoked" : "Not connected";
    return layout(
        "Google",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Google location</p>
            <h1>Connect this location</h1>
            <p class="lede">Status: %s. Tokens are stored encrypted and are never shown again.</p>
            %s
            <form method="post" action="/manage/google/connect" autocomplete="off">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Google account <input name="accountId" maxlength="128"></label>
              <label>Google location <input name="locationId" required maxlength="128"></label>
              <label>Refresh token <input name="refreshToken" type="password" required maxlength="400"></label>
              <label>Access token <input name="accessToken" type="password" required maxlength="400"></label>
              <button type="submit">Save connection</button>
            </form>
            <form method="post" action="/manage/google/revoke">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <button type="submit">Revoke sync</button>
            </form>
            <p><a href="/manage?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                esc(state),
                error == null || error.isBlank() ? "" : "<p class=\"error\">" + esc(error) + "</p>",
                esc(csrf),
                esc(slug),
                esc(csrf),
                esc(slug),
                esc(slug)));
  }

  static String locations(String csrf, List<String> slugs, Map<String, Object> report) {
    StringBuilder rows = new StringBuilder();
    Object raw = report.get("locations");
    if (raw instanceof List<?> list) {
      for (Object item : list) {
        if (!(item instanceof Map<?, ?> row)) continue;
        Object label = row.get("name") == null ? row.get("slug") : row.get("name");
        rows.append("<li><a href=\"/manage?slug=")
            .append(esc(String.valueOf(row.get("slug"))))
            .append("\">")
            .append(esc(String.valueOf(label)))
            .append("</a> opens ")
            .append(esc(String.valueOf(row.get("opens"))))
            .append(", actions ")
            .append(esc(String.valueOf(row.get("actions"))))
            .append("</li>");
      }
    }
    if (rows.isEmpty()) rows.append("<li>No other locations.</li>");
    StringBuilder money = new StringBuilder();
    Object revenue = report.get("revenueByCurrency");
    if (revenue instanceof Map<?, ?> map) {
      map.forEach(
          (currency, minor) ->
              money.append("<li>")
                  .append(esc(String.valueOf(currency)))
                  .append(" ")
                  .append(minor instanceof Number number ? number.longValue() / 100.0 : minor)
                  .append("</li>"));
    }
    if (money.isEmpty()) money.append("<li>No paid invoices.</li>");
    return layout(
        "Locations",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Authorized locations</p>
            <h1>Compare locations</h1>
            <p class="lede">Only locations this sign-in can open are listed. Amounts stay separate by currency.</p>
            <ul>%s</ul>
            <h2>Paid invoices by currency</h2>
            <ul>%s</ul>
            <p><a href="/manage">Back</a></p>
          </section>
        </main>
        """
            .formatted(rows, money));
  }

  static String account(String csrf, String slug, Map<String, Object> exported, String error) {
    String hold = exported.get("hold") == null ? "none" : String.valueOf(exported.get("hold"));
    String closure = closureText(exported.get("closure"));
    String message = error == null || error.isBlank() ? "" : "<p class=\"error\">" + esc(error) + "</p>";
    return layout(
        "Account",
        """
        <section class="card">
          <p class="kicker">Account</p>
          <h1>%s</h1>
          <p>Export covers this location only. Closure waits 90 days. The last owner cannot close it. A legal hold blocks deletion.</p>
          %s
          <p>Legal hold: %s</p>
          <p>Closure: %s</p>
          <p><a href="/api/account/export?slug=%s">Download account export</a></p>
          <form method="post" action="/manage/account/transfer">
            <input type="hidden" name="csrf" value="%s">
            <input type="hidden" name="slug" value="%s">
            <label>Transfer ownership to <input name="email" type="email" required></label>
            <button type="submit">Transfer ownership</button>
          </form>
          <form method="post" action="/manage/account/close">
            <input type="hidden" name="csrf" value="%s">
            <input type="hidden" name="slug" value="%s">
            <button type="submit">Close this account</button>
          </form>
          <form method="post" action="/manage/account/hold">
            <input type="hidden" name="csrf" value="%s">
            <input type="hidden" name="slug" value="%s">
            <label>Legal hold reason <input name="reason" maxlength="160"></label>
            <button type="submit">Set legal hold</button>
          </form>
          <form method="post" action="/manage/account/hold/clear">
            <input type="hidden" name="csrf" value="%s">
            <input type="hidden" name="slug" value="%s">
            <button type="submit">Clear legal hold</button>
          </form>
          <p><a href="/manage">Back</a></p>
        </section>
        """
            .formatted(esc(slug), message, esc(hold), esc(closure), esc(slug), esc(csrf), esc(slug), esc(csrf), esc(slug), esc(csrf), esc(slug), esc(csrf), esc(slug)));
  }

  private static String closureText(Object closure) {
    if (!(closure instanceof Map<?, ?> map)) return "open";
    Object until = map.get("purgeAfter");
    String when = "";
    if (until instanceof Number number) {
      when =
          " until "
              + DateTimeFormatter.ISO_LOCAL_DATE.format(
                  Instant.ofEpochMilli(number.longValue()).atZone(ZoneOffset.UTC));
    }
    return String.valueOf(map.get("status")) + when;
  }

  static String metrics(String csrf, CommercialMetrics.Report report) {
    StringBuilder body = new StringBuilder();
    body.append("<p>Paying accounts: ").append(report.payingAccounts()).append("</p>");
    body.append("<p>Renewals counted: ").append(report.renewals()).append("</p>");
    body.append("<p>Acquisition cost: ").append(esc(report.acquisitionCost())).append("</p>");
    body.append("<h2>Revenue by currency</h2>");
    appendMoney(body, report.revenueByCurrency());
    body.append("<h2>MRR by currency</h2>");
    appendMoney(body, report.mrrByCurrency());
    body.append("<h2>ARR by currency</h2>");
    appendMoney(body, report.arrByCurrency());
    return layout(
        "Commercial metrics",
        """
        <header class="bar">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>Karte</b></a>
          <nav>%s</nav>
        </header>
        <main class="wrap">
          <section class="card">
            <p class="kicker">Operator</p>
            <h1>Commercial metrics</h1>
            <p class="lede">Demo activity is excluded. Annual amounts are divided by 12 for MRR. Missing acquisition cost stays unknown.</p>
            %s
            <p class="links"><a href="/manage">Back</a></p>
          </section>
        </main>
        """
            .formatted(signOut(csrf), body.toString()));
  }

  private static void appendMoney(StringBuilder body, java.util.Map<String, Long> amounts) {
    if (amounts == null || amounts.isEmpty()) {
      body.append("<p>None.</p>");
      return;
    }
    body.append("<ul>");
    amounts.forEach(
        (currency, minor) ->
            body.append("<li>")
                .append(money(minor, currency))
                .append("</li>"));
    body.append("</ul>");
  }

  static String billing(String csrf, Company company, List<SubscriptionService.Invoice> invoices) {
    return billing(csrf, company, invoices, company == null ? "en" : company.locale());
  }

  static String billing(String csrf, Company company, List<SubscriptionService.Invoice> invoices, String lang) {
    String chosen = UiCatalog.lang(lang);
    StringBuilder rows = new StringBuilder();
    if (invoices == null || invoices.isEmpty()) {
      rows.append("<p>").append(esc(UiCatalog.text(chosen, "billing.empty"))).append("</p>");
    } else {
      rows.append("<table class=\"report-table\"><thead><tr><th>")
          .append(esc(UiCatalog.text(chosen, "billing.invoice")))
          .append("</th><th>")
          .append(esc(UiCatalog.text(chosen, "billing.subtotal")))
          .append("</th><th>")
          .append(esc(UiCatalog.text(chosen, "billing.tax")))
          .append("</th><th>")
          .append(esc(UiCatalog.text(chosen, "billing.total")))
          .append("</th><th>")
          .append(esc(UiCatalog.text(chosen, "billing.status")))
          .append("</th></tr></thead><tbody>");
      for (SubscriptionService.Invoice invoice : invoices) {
        String status =
            "failed".equals(invoice.status())
                ? UiCatalog.text(chosen, "billing.failed")
                : UiCatalog.text(chosen, "billing.paid");
        rows.append("<tr><td>")
            .append(esc(invoice.id()))
            .append("</td><td>")
            .append(esc(UiCatalog.money(chosen, invoice.subtotal(), invoice.currency())))
            .append("</td><td>")
            .append(esc(invoice.taxName()))
            .append(" ")
            .append(esc(UiCatalog.money(chosen, invoice.tax(), invoice.currency())))
            .append("</td><td>")
            .append(esc(UiCatalog.money(chosen, invoice.total(), invoice.currency())))
            .append("</td><td>")
            .append(esc(status))
            .append("</td></tr>");
      }
      rows.append("</tbody></table>");
    }
    return layout(
        UiCatalog.text(chosen, "billing.title"),
        """
        <header class="bar">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>%s</nav>
        </header>
        <main class="wrap">
          <section class="card">
            <p class="kicker">Organization settings</p>
            <h1>%s</h1>
            <p class="lede">Invoices for this organization. A failed payment stays marked Failed.</p>
            %s
            <p class="links"><a href="/manage">Back</a></p>
          </section>
        </main>
        """
            .formatted(esc(company.name()), signOut(csrf), esc(UiCatalog.text(chosen, "billing.title")), rows.toString()),
        "",
        chosen);
  }

  private static String money(long minor, String currency) {
    return esc(UiCatalog.money("en", minor, currency));
  }

  record RadarAlert(String title, String detail, String href, String action) {}

  static String radar(String csrf, Company company, List<RadarAlert> alerts) {
    StringBuilder rows = new StringBuilder();
    if (alerts == null || alerts.isEmpty()) {
      rows.append("<li>No alerts.</li>");
    } else {
      int rank = 1;
      for (RadarAlert alert : alerts) {
        rows.append("<li><p>")
            .append(rank++)
            .append(". ")
            .append(esc(alert.title()))
            .append("</p><p>")
            .append(esc(alert.detail()))
            .append("</p><p><a href=\"")
            .append(esc(alert.href()))
            .append("\">")
            .append(esc(alert.action()))
            .append("</a></p></li>");
      }
    }
    String body =
        """
        <header class="bar">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>%s</nav>
        </header>
        <main class="wrap">
          <section class="card">
            <p class="kicker">This location only</p>
            <h1>Daily operations</h1>
            <p class="lede">Open work for this location. Resolve the source to clear the alert.</p>
            <ul class="plain">%s</ul>
          </section>
        </main>
        """
            .formatted(esc(company.name()), signOut(csrf), rows);
    return layout("Daily operations", body);
  }

  static String created(BusinessService.Result result, String signIn, boolean reset) {
    String title = reset ? "New password" : "Business created";
    String lede =
        reset
            ? "Give the owner this new password. It replaces the old one and is shown only this once."
            : "Give the owner this sign-in. The password is stored hashed and is shown only this once.";
    return layout(
        title,
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">%s</p>
            <h1>%s</h1>
            <p class="lede">%s</p>
            %s
            <dl>
              <div><dt>Sign-in</dt><dd>%s</dd></div>
              <div><dt>Email</dt><dd>%s</dd></div>
              <div><dt>Password</dt><dd><input readonly value="%s"></dd></div>
            </dl>
            <div class="links">
              <a class="button" href="/manage/setup?slug=%s">Finish first publication</a>
              <a href="/places/%s/">Public page</a>
              <a href="/?brand=%s&amp;entry=menu">Guest card</a>
              <a href="/manage">Back</a>
            </div>
          </section>
        </main>
        """
            .formatted(
                esc(title),
                esc(result.name()),
                esc(lede),
                result.warning() == null || result.warning().isBlank() ? "" : error(result.warning()),
                esc(signIn),
                esc(result.email()),
                esc(result.password()),
                esc(result.slug()),
                esc(result.slug()),
                esc(result.slug())));
  }

  static String note(String message, String csrf) {
    return layout(
        "Management",
        """
        <header class="bar">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>Karte</b></a>
          %s
        </header>
        <main class="wrap">
          <section class="card">
            <h1>Management</h1>
            <p class="lede">%s</p>
            <p><a href="/manage">Back</a></p>
          </section>
        </main>
        """
            .formatted(signOut(csrf), esc(message)));
  }

  static String editor(String csrf, Company company, BrandProfile profile, String error, boolean saved, String warning) {
    return editor(csrf, company, profile, error, saved, false, warning, List.of());
  }

  static String editor(
      String csrf,
      Company company,
      BrandProfile profile,
      String error,
      boolean saved,
      String warning,
      List<CatalogClient.RevisionSummary> revisions) {
    return editor(csrf, company, profile, error, saved, false, warning, revisions);
  }

  static String editor(
      String csrf,
      Company company,
      BrandProfile profile,
      String error,
      boolean saved,
      boolean draft,
      String warning,
      List<CatalogClient.RevisionSummary> revisions) {
    StringBuilder body = new StringBuilder();
    body.append("""
        <header class="bar wide">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>
            <a href="/manage">Management</a>
            <a href="/analytics?company=%s">Analytics</a>
            %s
          </nav>
        </header>
        <main class="wrap wide">
          <section class="card">
            <p class="kicker">Business details</p>
            <h1>Edit</h1>
            <p class="lede">Save a draft to keep changes private. Publish when guests should see them. The page address stays the same.</p>
            <div class="links">
              <a href="/manage/prices?slug=%s">Change prices</a>
              <a href="/manage/placements?slug=%s">QR placements</a>
              <a href="/places/%s/">Public page</a>
              <a href="/?brand=%s&amp;entry=menu">Guest card</a>
            </div>
            %s
            %s
            %s
            <form class="editor" method="post" action="/manage/edit" autocomplete="off">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <input type="hidden" name="revision" value="%s">
              <label>Business name <input name="name" required maxlength="80" value="%s"></label>
              <label>Phone <input name="phone" type="tel" required maxlength="24" value="%s"></label>
              <label>Street <input name="street" required maxlength="120" value="%s"></label>
              <label>Postal code <input name="postalCode" maxlength="10" value="%s"></label>
              <label>City <input name="city" required maxlength="60" value="%s"></label>
              <label>Card location <input name="place" maxlength="60" value="%s"></label>
              <p class="hint">Shown under the name on the guest card. Leave it blank to use the city.</p>
              <label>Short description <textarea name="description" required maxlength="400" rows="3">%s</textarea></label>
              <label>About <textarea name="about" required maxlength="800" rows="4">%s</textarea></label>
        """
        .formatted(
            esc(company.name()),
            esc(company.slug()),
            signOut(csrf),
            esc(company.slug()),
            esc(company.slug()),
            esc(company.slug()),
            esc(company.slug()),
            saved && (warning == null || warning.isBlank())
                ? "<p class=\"ok\">Published. Guests can see this now.</p>"
                : draft && (warning == null || warning.isBlank())
                    ? "<p class=\"ok\">Draft saved. Guests still see the last published menu.</p>"
                    : "",
            warning == null || warning.isBlank() ? "" : error(warning),
            error(error),
            esc(csrf),
            esc(company.slug()),
            profile.revision() == null ? "" : Long.toString(profile.revision()),
            esc(profile.name()),
            esc(profile.phone()),
            esc(profile.street()),
            esc(profile.postalCode()),
            esc(profile.city()),
            esc(profile.place()),
            esc(profile.description()),
            esc(profile.about())));
    body.append(hoursBlock(profile));
    body.append(groupsBlock(profile));
    body.append(menusBlock(profile));
    body.append("<label>Details guests can scan for <textarea name=\"facts\" maxlength=\"600\" rows=\"4\">")
        .append(esc(String.join("\n", profile.facts() == null ? List.of() : profile.facts())))
        .append("</textarea></label><p class=\"hint\">One detail per line, such as WLAN or step-free entrance.</p>");
    body.append(linksBlock(profile));
    body.append("<div class=\"links\"><button type=\"submit\" class=\"secondary\" formaction=\"/manage/edit/draft\">Save draft</button>");
    body.append("<button type=\"submit\">Publish</button></div></form>");
    body.append(historyBlock(csrf, company, profile, revisions));
    body.append(templates());
    body.append("</section></main>");
    return layout("Edit " + company.name(), body.toString(), "<script src=\"/manage-edit.js?v=2\"></script>");
  }

  private static String hoursBlock(BrandProfile profile) {
    List<BrandProfile.Hour> hours = profile.hours() == null ? List.of() : profile.hours();
    StringBuilder html = new StringBuilder();
    html.append("<fieldset><legend>Opening hours</legend>");
    html.append("<p class=\"hint\">Use 26:00 for 02:00 the next morning.</p><div id=\"hour-rows\">");
    if (hours.isEmpty()) html.append(hourRow(null, 0));
    for (int i = 0; i < hours.size(); i++) html.append(hourRow(hours.get(i), i));
    html.append("</div><button type=\"button\" class=\"secondary\" data-add=\"hour-rows\" data-template=\"hour-template\">Add hours</button></fieldset>");
    return html.toString();
  }

  private static String hourRow(BrandProfile.Hour hour, int index) {
    String label = hour == null || hour.label() == null ? "" : hour.label();
    String open = hour == null || hour.open() == null ? "" : hour.open();
    String close = hour == null || hour.close() == null ? "" : hour.close();
    List<Integer> days = hour == null || hour.days() == null ? List.of() : hour.days();
    return """
        <div class="repeat hour">
          <div class="grid-3">
            <label>Label <input data-name="hourLabel" name="hourLabel" maxlength="40" value="%s" placeholder="Mo–Fr"></label>
            <label>Opens <input data-name="hourOpen" name="hourOpen" maxlength="5" value="%s" placeholder="09:00" inputmode="numeric"></label>
            <label>Closes <input data-name="hourClose" name="hourClose" maxlength="5" value="%s" placeholder="18:00" inputmode="numeric"></label>
          </div>
          %s
          <button type="button" class="text" data-remove=".hour">Remove</button>
        </div>
        """
        .formatted(esc(label), esc(open), esc(close), dayBoxes(days, index));
  }

  private static String dayBoxes(List<Integer> selected, int index) {
    String[] labels = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
    StringBuilder html = new StringBuilder("<div class=\"days\">");
    for (int day = 0; day < labels.length; day++) {
      html.append("<label><input type=\"checkbox\" data-name=\"days$\" name=\"days")
          .append(index)
          .append("\" value=\"")
          .append(day)
          .append(selected.contains(day) ? "\" checked> " : "\"> ")
          .append(labels[day])
          .append("</label>");
    }
    html.append("</div>");
    return html.toString();
  }

  private static String groupsBlock(BrandProfile profile) {
    List<BrandProfile.MenuGroup> groups = profile.groups() == null ? List.of() : profile.groups();
    StringBuilder html = new StringBuilder();
    html.append("<fieldset><legend>Menu</legend>");
    html.append("<p class=\"hint\">Dishes appear on the public page. A dining guest card shows them too.</p><div id=\"menu-groups\">");
    if (groups.isEmpty()) html.append(groupBlock(null, 0));
    for (int i = 0; i < groups.size(); i++) html.append(groupBlock(groups.get(i), i));
    html.append("</div><button type=\"button\" class=\"secondary\" data-add=\"menu-groups\" data-template=\"group-template\">Add a group</button></fieldset>");
    html.append("<div class=\"price-preview\" id=\"menu-preview\"><h2>Preview</h2></div>");
    return html.toString();
  }

  private static String groupBlock(BrandProfile.MenuGroup group, int index) {
    String title = group == null || group.title() == null ? "" : group.title();
    String note = group == null || group.note() == null ? "" : group.note();
    List<BrandProfile.Dish> items = group == null || group.items() == null ? List.of() : group.items();
    StringBuilder html = new StringBuilder();
    html.append("<section class=\"repeat group\"><div class=\"grid-2\">");
    String id = group == null || group.id() == null ? "" : group.id();
    html.append("<input type=\"hidden\" data-name=\"groupId\" name=\"groupId\" value=\"")
        .append(esc(id))
        .append("\">");
    html.append("<label>Group <input data-name=\"groupTitle\" name=\"groupTitle\" maxlength=\"60\" value=\"")
        .append(esc(title))
        .append("\" placeholder=\"Kitchen\"></label>");
    html.append("<label>Note <input data-name=\"groupNote\" name=\"groupNote\" maxlength=\"80\" value=\"")
        .append(esc(note))
        .append("\" placeholder=\"Lunch and evening\"></label></div><div class=\"items\">");
    if (items.isEmpty()) html.append(dishRow(null, index));
    for (BrandProfile.Dish item : items) html.append(dishRow(item, index));
    html.append("</div><button type=\"button\" class=\"secondary\" data-add=\"dish\">Add a dish</button>");
    html.append("<button type=\"button\" class=\"text\" data-remove=\".group\">Remove group</button></section>");
    return html.toString();
  }

  private static String dishRow(BrandProfile.Dish dish, int group) {
    String name = dish == null || dish.name() == null ? "" : dish.name();
    String detail = dish == null || dish.detail() == null ? "" : dish.detail();
    String price = dish == null || dish.price() == null ? "" : dish.price();
    String id = dish == null || dish.id() == null ? "" : dish.id();
    return """
        <div class="repeat item">
          <input type="hidden" data-name="itemId" name="itemId%d" value="%s">
          <div class="grid-3">
            <label>Dish <input data-name="itemName" name="itemName%d" maxlength="80" value="%s"></label>
            <label>Detail <input data-name="itemDetail" name="itemDetail%d" maxlength="120" value="%s"></label>
            <label>Price <input data-name="itemPrice" name="itemPrice%d" maxlength="24" inputmode="decimal" value="%s"></label>
          </div>
          <button type="button" class="text" data-remove=".item">Remove dish</button>
        </div>
        """
        .formatted(group, esc(id), group, esc(name), group, esc(detail), group, esc(price));
  }

  private static String menusBlock(BrandProfile profile) {
    List<BrandProfile.MenuLink> menus = profile.menus() == null ? List.of() : profile.menus();
    StringBuilder html = new StringBuilder();
    html.append("<fieldset><legend>Menu links</legend>");
    html.append("<p class=\"hint\">A PDF or web menu. These links are what a standard guest card opens.</p><div id=\"menu-links\">");
    if (menus.isEmpty()) html.append(menuRow(null));
    for (BrandProfile.MenuLink menu : menus) html.append(menuRow(menu));
    html.append("</div><button type=\"button\" class=\"secondary\" data-add=\"menu-links\" data-template=\"menu-template\">Add a menu link</button></fieldset>");
    return html.toString();
  }

  private static String menuRow(BrandProfile.MenuLink menu) {
    String title = menu == null || menu.title() == null ? "" : menu.title();
    String detail = menu == null || menu.detail() == null ? "" : menu.detail();
    String href = menu == null || menu.href() == null ? "" : menu.href();
    return """
        <div class="repeat menu-link">
          <div class="grid-3">
            <label>Title <input data-name="menuTitle" name="menuTitle" maxlength="80" value="%s"></label>
            <label>Detail <input data-name="menuDetail" name="menuDetail" maxlength="120" value="%s"></label>
            <label>https link <input data-name="menuHref" name="menuHref" maxlength="400" value="%s" placeholder="https://"></label>
          </div>
          <button type="button" class="text" data-remove=".menu-link">Remove</button>
        </div>
        """
        .formatted(esc(title), esc(detail), esc(href));
  }

  private static String linksBlock(BrandProfile profile) {
    List<BrandProfile.Link> links = profile.links() == null ? List.of() : profile.links();
    StringBuilder html = new StringBuilder();
    html.append("<fieldset><legend>Links</legend><div id=\"social-links\">");
    if (links.isEmpty()) html.append(linkRow(null));
    for (BrandProfile.Link link : links) html.append(linkRow(link));
    html.append("</div><button type=\"button\" class=\"secondary\" data-add=\"social-links\" data-template=\"link-template\">Add a link</button></fieldset>");
    return html.toString();
  }

  private static String linkRow(BrandProfile.Link link) {
    String label = link == null || link.label() == null ? "" : link.label();
    String href = link == null || link.href() == null ? "" : link.href();
    return """
        <div class="repeat social">
          <div class="grid-2">
            <label>Name <input data-name="linkLabel" name="linkLabel" maxlength="40" value="%s" placeholder="Instagram"></label>
            <label>https link <input data-name="linkHref" name="linkHref" maxlength="400" value="%s" placeholder="https://"></label>
          </div>
          <button type="button" class="text" data-remove=".social">Remove</button>
        </div>
        """
        .formatted(esc(label), esc(href));
  }

  private static String templates() {
    return """
        <template id="hour-template">
          <div class="repeat hour">
            <div class="grid-3">
              <label>Label <input data-name="hourLabel" maxlength="40" placeholder="Mo–Fr"></label>
              <label>Opens <input data-name="hourOpen" maxlength="5" placeholder="09:00" inputmode="numeric"></label>
              <label>Closes <input data-name="hourClose" maxlength="5" placeholder="18:00" inputmode="numeric"></label>
            </div>
            <div class="days">
              <label><input type="checkbox" data-name="days$" value="0"> Sun</label>
              <label><input type="checkbox" data-name="days$" value="1"> Mon</label>
              <label><input type="checkbox" data-name="days$" value="2"> Tue</label>
              <label><input type="checkbox" data-name="days$" value="3"> Wed</label>
              <label><input type="checkbox" data-name="days$" value="4"> Thu</label>
              <label><input type="checkbox" data-name="days$" value="5"> Fri</label>
              <label><input type="checkbox" data-name="days$" value="6"> Sat</label>
            </div>
            <button type="button" class="text" data-remove=".hour">Remove</button>
          </div>
        </template>
        <template id="dish-template">
          <div class="repeat item">
            <input type="hidden" data-name="itemId" value="">
            <div class="grid-3">
              <label>Dish <input data-name="itemName" maxlength="80"></label>
              <label>Detail <input data-name="itemDetail" maxlength="120"></label>
              <label>Price <input data-name="itemPrice" maxlength="24"></label>
            </div>
            <button type="button" class="text" data-remove=".item">Remove dish</button>
          </div>
        </template>
        <template id="group-template">
          <section class="repeat group">
            <input type="hidden" data-name="groupId" value="">
            <div class="grid-2">
              <label>Group <input data-name="groupTitle" maxlength="60" placeholder="Kitchen"></label>
              <label>Note <input data-name="groupNote" maxlength="80"></label>
            </div>
            <div class="items">
              <div class="repeat item">
                <input type="hidden" data-name="itemId" value="">
                <div class="grid-3">
                  <label>Dish <input data-name="itemName" maxlength="80"></label>
                  <label>Detail <input data-name="itemDetail" maxlength="120"></label>
                  <label>Price <input data-name="itemPrice" maxlength="24"></label>
                </div>
                <button type="button" class="text" data-remove=".item">Remove dish</button>
              </div>
            </div>
            <button type="button" class="secondary" data-add="dish">Add a dish</button>
            <button type="button" class="text" data-remove=".group">Remove group</button>
          </section>
        </template>
        <template id="menu-template">
          <div class="repeat menu-link">
            <div class="grid-3">
              <label>Title <input data-name="menuTitle" maxlength="80"></label>
              <label>Detail <input data-name="menuDetail" maxlength="120"></label>
              <label>https link <input data-name="menuHref" maxlength="400" placeholder="https://"></label>
            </div>
            <button type="button" class="text" data-remove=".menu-link">Remove</button>
          </div>
        </template>
        <template id="link-template">
          <div class="repeat social">
            <div class="grid-2">
              <label>Name <input data-name="linkLabel" maxlength="40" placeholder="Instagram"></label>
              <label>https link <input data-name="linkHref" maxlength="400" placeholder="https://"></label>
            </div>
            <button type="button" class="text" data-remove=".social">Remove</button>
          </div>
        </template>
        """;
  }

  static String setup(
      String csrf, Company company, BrandProfile profile, String error, boolean saved, String warning) {
    StringBuilder body = new StringBuilder();
    body.append("""
        <header class="bar wide">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>
            <a href="/manage/edit?slug=%s">Full edit</a>
            %s
          </nav>
        </header>
        <main class="wrap wide">
          <section class="card">
            <p class="kicker">First publication</p>
            <h1>Set up %s</h1>
            <p class="lede">Preview the saved page, add contacts and a booking link, then publish. No files need to be edited. Contact and booking links must start with https://.</p>
            <p class="links"><a href="/manage/setup/preview?slug=%s">Preview the saved page</a></p>
            %s
            %s
            %s
            <ol class="setup-steps">
              <li>Business type: %s</li>
              <li>Contacts and links</li>
              <li>Opening hours</li>
              <li>Currency: Euro (€)</li>
              <li>Menu</li>
              <li>Printable test scan</li>
            </ol>
            <form class="editor" method="post" action="/manage/setup" autocomplete="off">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <input type="hidden" name="revision" value="%s">
              <input type="hidden" name="name" value="%s">
              <input type="hidden" name="description" value="%s">
              <input type="hidden" name="about" value="%s">
              <input type="hidden" name="street" value="%s">
              <input type="hidden" name="postalCode" value="%s">
              <input type="hidden" name="city" value="%s">
              <input type="hidden" name="place" value="%s">
              <label>Phone <input name="phone" type="tel" required maxlength="24" value="%s"></label>
              <label>Currency
                <select name="currency" required>
                  <option value="EUR" selected>Euro (€)</option>
                </select>
              </label>
        """
        .formatted(
            esc(company.name()),
            esc(company.slug()),
            signOut(csrf),
            esc(company.name()),
            esc(company.slug()),
            saved && (warning == null || warning.isBlank())
                ? "<p class=\"ok\">Published. Scan the printed card, then open the guest card.</p>"
                : "",
            warning == null || warning.isBlank() ? "" : error(warning),
            error(error),
            esc(company.category()),
            esc(csrf),
            esc(company.slug()),
            profile.revision() == null ? "" : Long.toString(profile.revision()),
            esc(profile.name()),
            esc(profile.description()),
            esc(profile.about()),
            esc(profile.street()),
            esc(profile.postalCode()),
            esc(profile.city()),
            esc(profile.place()),
            esc(profile.phone())));
    body.append(hoursBlock(profile));
    body.append(groupsBlock(profile));
    body.append(menusBlock(profile));
    body.append("<label>Booking link <input name=\"booking\" maxlength=\"400\" value=\"")
        .append(esc(bookingHref(profile)))
        .append("\" placeholder=\"https://\"></label>");
    body.append(linksBlock(withoutBooking(profile)));
    body.append("<div class=\"links\"><button type=\"submit\">Publish first menu</button></div></form>");
    body.append("<h2>Printable test scan</h2>");
    body.append("<p class=\"hint\">Download the QR cards, scan the table card, and check that the menu and prices match.</p>");
    body.append("<div class=\"links\">");
    body.append("<a href=\"/places/").append(esc(company.slug())).append("/\">Public page</a>");
    body.append("<a href=\"/?brand=").append(esc(company.slug())).append("&amp;entry=menu\">Guest card</a>");
    body.append("<a href=\"/?brand=").append(esc(company.slug())).append("&amp;print=cards\">Download QR cards</a>");
    body.append("<a href=\"/manage/placements/print?slug=").append(esc(company.slug())).append("\">Print location cards</a>");
    body.append("<a href=\"/analytics?company=").append(esc(company.slug())).append("\">First dashboard</a>");
    body.append("</div></section></main>");
    return layout(
        "Set up " + company.name(), body.toString(), "<script src=\"/manage-edit.js?v=2\"></script>");
  }

  static String setupPreview(Company company, BrandProfile profile) {
    StringBuilder body = new StringBuilder();
    body.append("<main class=\"wrap\"><section class=\"card\">");
    body.append("<p class=\"kicker\">Preview</p>");
    body.append("<h1>").append(esc(profile.name())).append("</h1>");
    body.append("<p>").append(esc(profile.description())).append("</p>");
    body.append("<p>").append(esc(profile.street())).append(", ").append(esc(profile.city())).append("</p>");
    body.append("<p>").append(esc(profile.phone())).append("</p>");
    if (profile.groups() != null) {
      for (BrandProfile.MenuGroup group : profile.groups()) {
        body.append("<h2>").append(esc(group.title())).append("</h2><ul>");
        if (group.items() != null) {
          for (BrandProfile.Dish dish : group.items()) {
            body.append("<li>").append(esc(dish.name())).append(" · ").append(esc(dish.price())).append("</li>");
          }
        }
        body.append("</ul>");
      }
    }
    body.append("<p class=\"hint\">This preview uses the saved page. It does not publish a new revision.</p>");
    body.append("<p><a href=\"/manage/setup?slug=").append(esc(company.slug())).append("\">Back to first publication</a></p>");
    body.append("</section></main>");
    return layout("Preview " + company.name(), body.toString());
  }

  private static BrandProfile withoutBooking(BrandProfile profile) {
    if (profile.links() == null) return profile;
    List<BrandProfile.Link> links = profile.links().stream().filter(link -> !"Booking".equals(link.label())).toList();
    return new BrandProfile(
        profile.name(),
        profile.description(),
        profile.about(),
        profile.street(),
        profile.postalCode(),
        profile.city(),
        profile.place(),
        profile.phone(),
        profile.hours(),
        profile.menus(),
        profile.groups(),
        profile.facts(),
        links,
        profile.revision());
  }

  private static String bookingHref(BrandProfile profile) {
    if (profile.links() == null) return "";
    for (BrandProfile.Link link : profile.links()) {
      if ("Booking".equals(link.label())) return link.href() == null ? "" : link.href();
    }
    return "";
  }

  static String prices(
      String csrf, Company company, BrandProfile profile, String error, boolean saved, boolean draft, String warning) {
    StringBuilder body = new StringBuilder();
    body.append("""
        <header class="bar wide">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>
            <a href="/manage/edit?slug=%s">Full edit</a>
            %s
          </nav>
        </header>
        <main class="wrap wide">
          <section class="card">
            <p class="kicker">Menu prices</p>
            <h1>Change a price</h1>
            <p class="lede">Edit the amount, check the preview, then publish. A draft stays off the guest card and the public page.</p>
            %s
            %s
            %s
            <form class="editor price-editor" method="post" action="/manage/prices" autocomplete="off">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <input type="hidden" name="revision" value="%s">
        """
        .formatted(
            esc(company.name()),
            esc(company.slug()),
            signOut(csrf),
            saved && (warning == null || warning.isBlank())
                ? "<p class=\"ok\">" + (draft ? "Draft saved. Guests still see the last published menu." : "Published. Guests can see this now.") + "</p>"
                : "",
            warning == null || warning.isBlank() ? "" : error(warning),
            error(error),
            esc(csrf),
            esc(company.slug()),
            profile.revision() == null ? "" : Long.toString(profile.revision())));
    List<BrandProfile.MenuGroup> groups = profile.groups() == null ? List.of() : profile.groups();
    body.append("<div class=\"price-preview\"><h2>Preview</h2>");
    for (int g = 0; g < groups.size(); g++) {
      BrandProfile.MenuGroup group = groups.get(g);
      body.append("<h3>").append(esc(group.title() == null ? "" : group.title())).append("</h3>");
      List<BrandProfile.Dish> items = group.items() == null ? List.of() : group.items();
      for (int i = 0; i < items.size(); i++) {
        BrandProfile.Dish item = items.get(i);
        String price = item.price() == null ? "" : item.price();
        body.append("<label>")
            .append(esc(item.name() == null ? "Dish" : item.name()))
            .append(" <input name=\"itemPrice")
            .append(g)
            .append("\" maxlength=\"24\" inputmode=\"decimal\" value=\"")
            .append(esc(price))
            .append("\"></label>");
        body.append("<p class=\"preview-row\"><span>")
            .append(esc(item.name() == null ? "" : item.name()))
            .append("</span><b data-preview-price>")
            .append(esc(price))
            .append("</b></p>");
      }
    }
    body.append("</div>");
    body.append("<div class=\"links\"><button type=\"submit\" class=\"secondary\" formaction=\"/manage/prices/draft\">Save draft</button>");
    body.append("<button type=\"submit\">Publish</button></div></form></section></main>");
    return layout(
        "Prices " + company.name(), body.toString(), "<script src=\"/manage-prices.js?v=1\"></script>");
  }

  private static String historyBlock(
      String csrf, Company company, BrandProfile profile, List<CatalogClient.RevisionSummary> revisions) {
    if (revisions == null || revisions.size() < 2) return "";
    StringBuilder html = new StringBuilder();
    html.append("<h2>Earlier saves</h2>");
    html.append("<p class=\"hint\">Restoring a save writes a new revision. Guests then see that menu.</p><ul>");
    long current = profile.revision() == null ? -1 : profile.revision();
    for (CatalogClient.RevisionSummary row : revisions) {
      html.append("<li>Revision ")
          .append(row.revision())
          .append(" · ")
          .append(esc(row.editor() == null ? "" : row.editor()))
          .append(" · ")
          .append(esc(row.createdAt() == null ? "" : row.createdAt()));
      if (row.revision() != current) {
        html.append(
                "<form method=\"post\" action=\"/manage/edit/revert\"><input type=\"hidden\" name=\"csrf\" value=\"")
            .append(esc(csrf))
            .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
            .append(esc(company.slug()))
            .append("\"><input type=\"hidden\" name=\"revision\" value=\"")
            .append(profile.revision() == null ? "" : Long.toString(profile.revision()))
            .append("\"><input type=\"hidden\" name=\"target\" value=\"")
            .append(row.revision())
            .append("\"><button type=\"submit\" class=\"text\">Restore this save</button></form>");
      }
      html.append("</li>");
    }
    html.append("</ul>");
    return html.toString();
  }

  private static String rows(List<BusinessRow> rows, String csrf) {
    if (rows.isEmpty()) return "<p class=\"muted\">No businesses yet.</p>";
    StringBuilder html = new StringBuilder();
    for (BusinessRow row : rows) {
      html.append("<article class=\"row\"><div><h3>")
          .append(esc(row.name()))
          .append("</h3><p>")
          .append(esc(row.detail()))
          .append("</p><p>")
          .append(row.email().isBlank() ? "No owner sign-in" : "Owner: " + esc(row.email()))
          .append("</p><div class=\"links\"><a href=\"/places/")
          .append(esc(row.slug()))
          .append("/\">Public page</a><a href=\"/manage/edit?slug=")
          .append(esc(row.slug()))
          .append("\">Edit</a><a href=\"/?brand=")
          .append(esc(row.slug()))
          .append("&amp;entry=menu\">Guest card</a></div></div>");
      if (!row.email().isBlank()) {
        html.append("<form method=\"post\" action=\"/manage/password\"><input type=\"hidden\" name=\"csrf\" value=\"")
            .append(esc(csrf))
            .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
            .append(esc(row.slug()))
            .append("\"><button type=\"submit\">New owner password</button></form>");
      }
      html.append("</article>");
    }
    return html.toString();
  }

  private static String options(String selected) {
    StringBuilder html = new StringBuilder();
    for (String[] option : new String[][] {{"restaurant", "Restaurant"}, {"cafe", "Café"}, {"bar", "Bar"}, {"barbershop", "Barbershop"}, {"other", "Other"}}) {
      html.append("<option value=\"")
          .append(option[0])
          .append(option[0].equals(selected) ? "\" selected>" : "\">")
          .append(option[1])
          .append("</option>");
    }
    return html.toString();
  }

  static String team(
      String csrf,
      String slug,
      List<MembershipRepository.Member> members,
      String inviteLink,
      String error) {
    StringBuilder rows = new StringBuilder();
    for (MembershipRepository.Member member : members) {
      rows.append("<li><b>")
          .append(esc(member.email()))
          .append("</b> · ")
          .append(esc(member.role()))
          .append(
              "<form method=\"post\" action=\"/manage/team/remove\"><input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(slug))
          .append("\"><input type=\"hidden\" name=\"accountId\" value=\"")
          .append(member.accountId())
          .append("\"><button type=\"submit\">Remove</button></form></li>");
    }
    String link =
        inviteLink == null || inviteLink.isBlank()
            ? ""
            : "<p class=\"lede\">Invitation link, shown once: <a href=\""
                + esc(inviteLink)
                + "\">"
                + esc(inviteLink)
                + "</a></p>";
    return layout(
        "Team",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Team</p>
            <h1>People at this location</h1>
            %s
            %s
            <ul>%s</ul>
            <form method="post" action="/manage/team/invite">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Email <input name="email" type="email" required></label>
              <label>Role
                <select name="role">
                  <option value="staff">Staff</option>
                  <option value="manager">Manager</option>
                  <option value="admin">Admin</option>
                </select>
              </label>
              <button type="submit">Create invitation</button>
            </form>
            <p><a href="/manage">Back</a></p>
          </section>
        </main>
        """
            .formatted(error(error), link, rows, esc(csrf), esc(slug)));
  }

  static String invite(String csrf, String token, String error) {
    boolean open = error == null || error.isBlank();
    String form =
        open
            ? """
            <form method="post" action="/manage/invite">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="token" value="%s">
              <label>Password <input name="password" type="password" autocomplete="new-password" required minlength="10"></label>
              <button type="submit">Accept invitation</button>
            </form>
            """
                .formatted(esc(csrf), esc(token == null ? "" : token))
            : "<p><a href=\"/manage\">Back to sign in</a></p>";
    return layout(
        "Join the team",
        """
        <div class="login-shell">
          <main class="card">
            <p class="kicker">Invitation</p>
            <h1>Join this location</h1>
            %s
            %s
          </main>
        </div>
        """
            .formatted(error(error), form));
  }

  static String recover(String csrf, String message) {
    return layout(
        "Reset password",
        """
        <div class="login-shell">
          <main class="card">
            <p class="kicker">Management</p>
            <h1>Reset password</h1>
            <p class="lede">%s</p>
            <form method="post" action="/manage/recover">
              <input type="hidden" name="csrf" value="%s">
              <label>Email <input name="email" type="email" required></label>
              <button type="submit">Send reset link</button>
            </form>
            <p><a href="/manage">Back to sign in</a></p>
          </main>
        </div>
        """
            .formatted(esc(message == null || message.isBlank() ? "Enter the email for this sign-in." : message), esc(csrf)));
  }

  static String reset(String csrf, String token, String error) {
    boolean open = error == null || error.isBlank();
    String form =
        open
            ? """
            <form method="post" action="/manage/reset">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="token" value="%s">
              <label>New password <input name="password" type="password" minlength="10" required></label>
              <button type="submit">Save password</button>
            </form>
            """
                .formatted(esc(csrf), esc(token == null ? "" : token))
            : "<p><a href=\"/manage/recover\">Request a new link</a></p>";
    return layout(
        "Choose a password",
        """
        <div class="login-shell">
          <main class="card">
            <h1>Choose a password</h1>
            %s
            %s
          </main>
        </div>
        """
            .formatted(error(error), form));
  }

  static String signup(String csrf, String message) {
    return signup(csrf, message, "en");
  }

  static String signup(String csrf, String message, String lang) {
    String chosen = UiCatalog.lang(lang);
    return layout(
        UiCatalog.text(chosen, "signup.title"),
        """
        <div class="login-shell">
          <main class="card">
            <p class="links"><a href="/manage/signup?lang=de">DE</a> <a href="/manage/signup?lang=en">EN</a> <a href="/manage/signup?lang=ka">KA</a></p>
            <h1>%s</h1>
            <p class="lede">%s</p>
            %s
            <form method="post" action="/manage/signup?lang=%s">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="lang" value="%s">
              <label>%s <input name="email" type="email" required></label>
              <label>%s <input name="password" type="password" minlength="10" required></label>
              <button type="submit">%s</button>
            </form>
            <p><a href="/manage">%s</a></p>
          </main>
        </div>
        """
            .formatted(
                esc(UiCatalog.text(chosen, "signup.title")),
                esc(UiCatalog.text(chosen, "signup.lede")),
                message == null || message.isBlank() ? "" : "<p class=\"error\">" + esc(message) + "</p>",
                esc(chosen),
                esc(csrf),
                esc(chosen),
                esc(UiCatalog.text(chosen, "signup.email")),
                esc(UiCatalog.text(chosen, "signup.password")),
                esc(UiCatalog.text(chosen, "signup.submit")),
                esc(UiCatalog.text(chosen, "signup.signin"))),
        "",
        chosen);
  }

  static String onboarding(String csrf, OnboardingStore.Progress progress, String error) {
    return onboarding(csrf, progress, error, "en");
  }

  static String onboarding(String csrf, OnboardingStore.Progress progress, String error, String lang) {
    String chosen = UiCatalog.lang(lang);
    String step = progress == null ? "type" : progress.step();
    String fields =
        switch (step) {
          case "profile" ->
              """
              <label>%s <input name="businessName" value="%s" required></label>
              <label>%s <input name="city" value="%s" required></label>
              <label>%s <input name="street" value="%s"></label>
              <label>%s <input name="phone" value="%s"></label>
              <label>%s <input name="description" value="%s" required></label>
              """
                  .formatted(
                      esc(UiCatalog.text(chosen, "onboarding.name")),
                      esc(nz(progress.businessName())),
                      esc(UiCatalog.text(chosen, "onboarding.city")),
                      esc(nz(progress.city())),
                      esc(UiCatalog.text(chosen, "onboarding.street")),
                      esc(nz(progress.street())),
                      esc(UiCatalog.text(chosen, "onboarding.phone")),
                      esc(nz(progress.phone())),
                      esc(UiCatalog.text(chosen, "onboarding.description")),
                      esc(nz(progress.description())));
          case "menu" ->
              "<label>"
                  + esc(UiCatalog.text(chosen, "onboarding.menu"))
                  + " <input name=\"menuNote\" value=\""
                  + esc(nz(progress.menuNote()))
                  + "\" required></label>";
          case "hours" ->
              "<label>"
                  + esc(UiCatalog.text(chosen, "onboarding.hours"))
                  + " <input name=\"hoursNote\" value=\""
                  + esc(nz(progress.hoursNote()))
                  + "\" required></label>";
          case "trial" -> "<p>" + esc(UiCatalog.text(chosen, "onboarding.trial")) + "</p>";
          case "done" ->
              "<p>"
                  + esc(UiCatalog.text(chosen, "onboarding.done").formatted(nz(progress.organizationSlug())))
                  + "</p>";
          default -> typeOptions(progress == null ? "" : progress.businessType(), chosen);
        };
    String form =
        "done".equals(step)
            ? fields
            : """
              <form method="post" action="/manage/onboarding?lang=%s">
                <input type="hidden" name="csrf" value="%s">
                <input type="hidden" name="lang" value="%s">
                %s
                <button type="submit">%s</button>
              </form>
              """
                  .formatted(esc(chosen), esc(csrf), esc(chosen), fields, esc(UiCatalog.text(chosen, "onboarding.save")));
    return layout(
        UiCatalog.text(chosen, "onboarding.title"),
        """
        <main class="wrap">
          <section class="card">
            <p class="links"><a href="/manage/onboarding?lang=de">DE</a> <a href="/manage/onboarding?lang=en">EN</a> <a href="/manage/onboarding?lang=ka">KA</a></p>
            <p class="kicker">%s</p>
            <h1>%s</h1>
            <p class="lede">%s</p>
            %s
            %s
            <form method="post" action="/manage/logout">
              <input type="hidden" name="csrf" value="%s">
              <button type="submit" class="text">%s</button>
            </form>
          </section>
        </main>
        """
            .formatted(
                esc(UiCatalog.text(chosen, "onboarding.kicker")),
                esc(UiCatalog.text(chosen, "onboarding.title")),
                esc(UiCatalog.text(chosen, "onboarding.lede").formatted(step)),
                error == null || error.isBlank() ? "" : "<p class=\"error\">" + esc(error) + "</p>",
                "done".equals(step) ? form + "<p class=\"links\"><a href=\"/manage\">" + esc(UiCatalog.text(chosen, "onboarding.desk")) + "</a></p>" : form,
                esc(csrf),
                esc(UiCatalog.text(chosen, "onboarding.signout"))),
        "",
        chosen);
  }

  private static String typeOptions(String selected, String lang) {
    String current = selected == null ? "" : selected;
    StringBuilder options =
        new StringBuilder("<label>" + esc(UiCatalog.text(lang, "onboarding.type")) + " <select name=\"businessType\">");
    for (String[] option :
        new String[][] {
          {"cafe", UiCatalog.text(lang, "kind.cafe")},
          {"restaurant", UiCatalog.text(lang, "kind.restaurant")},
          {"bar", UiCatalog.text(lang, "kind.bar")},
          {"barbershop", UiCatalog.text(lang, "kind.barbershop")},
          {"other", UiCatalog.text(lang, "kind.other")}
        }) {
      options
          .append("<option value=\"")
          .append(option[0])
          .append("\"")
          .append(option[0].equals(current) ? " selected" : "")
          .append(">")
          .append(esc(option[1]))
          .append("</option>");
    }
    return options.append("</select></label>").toString();
  }

  private static String nz(String value) {
    return value == null ? "" : value;
  }

  static String verified(String message) {
    return layout(
        "Email",
        """
        <div class="login-shell">
          <main class="card">
            <h1>Email</h1>
            <p class="lede">%s</p>
            <p><a href="/manage">Sign in</a></p>
          </main>
        </div>
        """
            .formatted(esc(message)));
  }

  static String placements(
      String csrf, Company company, List<CatalogClient.Placement> rows, String error, String createdId) {
    StringBuilder body = new StringBuilder();
    body.append("""
        <header class="bar wide">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>
            <a href="/manage/edit?slug=%s">Edit</a>
            %s
          </nav>
        </header>
        <main class="wrap wide">
          <section class="card">
            <p class="kicker">Printed codes</p>
            <h1>QR placements</h1>
            <p class="lede">Each code belongs to this location. A table card opens the menu. A bill card opens the review page. Older cards that still use the brand address keep working.</p>
            <p class="links"><a href="/manage/placements/print?slug=%s">Print cards for this location</a> · <a href="/manage/placements/report?slug=%s">Compare placement activity</a> · <a href="/manage/weekly?slug=%s">Weekly menu report</a></p>
            %s
            %s
            <form method="post" action="/manage/placements" autocomplete="off">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Card
                <select name="kind">
                  <option value="table">Table</option>
                  <option value="bill">Bill</option>
                </select>
              </label>
              <label>Campaign <input name="campaign" required maxlength="40" placeholder="lunch"></label>
              <label>Placement name <input name="label" required maxlength="80" placeholder="Table 4"></label>
              <button type="submit">Create code</button>
            </form>
        """
            .formatted(
                esc(company.name()),
                esc(company.slug()),
                signOut(csrf),
                esc(company.slug()),
                esc(company.slug()),
                esc(company.slug()),
                error(error),
                createdId == null || createdId.isBlank()
                    ? ""
                    : "<p class=\"ok\">Code ready: <a href=\"/q/"
                        + esc(createdId)
                        + "\">/q/"
                        + esc(createdId)
                        + "</a></p>",
                esc(csrf),
                esc(company.slug())));
    if (rows.isEmpty()) {
      body.append("<p class=\"hint\">No placement codes yet.</p>");
    } else {
      body.append("<ul class=\"plain\">");
      for (CatalogClient.Placement row : rows) {
        body.append("<li><b>")
            .append(esc(row.label()))
            .append("</b> · ")
            .append(esc(row.campaign()))
            .append(" · <a href=\"/q/")
            .append(esc(row.id()))
            .append("\">/q/")
            .append(esc(row.id()))
            .append("</a>");
        if (row.paused()) body.append(" · paused");
        body.append("<form method=\"post\" action=\"/manage/placements/pause\">");
        body.append("<input type=\"hidden\" name=\"csrf\" value=\"").append(esc(csrf)).append("\">");
        body.append("<input type=\"hidden\" name=\"slug\" value=\"").append(esc(company.slug())).append("\">");
        body.append("<input type=\"hidden\" name=\"id\" value=\"").append(esc(row.id())).append("\">");
        body.append("<input type=\"hidden\" name=\"paused\" value=\"").append(row.paused() ? "false" : "true").append("\">");
        body.append("<button type=\"submit\">").append(row.paused() ? "Resume" : "Pause").append("</button>");
        body.append("<p class=\"links\"><a href=\"/manage/placements/")
            .append(esc(row.id()))
            .append("/card.svg?slug=")
            .append(esc(company.slug()))
            .append("\">Download SVG</a> <a href=\"/manage/placements/")
            .append(esc(row.id()))
            .append("/card.png?slug=")
            .append(esc(company.slug()))
            .append("\">Download PNG</a></p>");
        body.append("</form>");
        body.append("<form method=\"post\" action=\"/manage/placements/reassign\">");
        body.append("<input type=\"hidden\" name=\"csrf\" value=\"").append(esc(csrf)).append("\">");
        body.append("<input type=\"hidden\" name=\"slug\" value=\"").append(esc(company.slug())).append("\">");
        body.append("<input type=\"hidden\" name=\"id\" value=\"").append(esc(row.id())).append("\">");
        boolean bill = row.destination() != null && row.destination().contains("entry=review");
        body.append("<label>Reassign card <select name=\"kind\">");
        body.append("<option value=\"table\"").append(bill ? "" : " selected").append(">Table</option>");
        body.append("<option value=\"bill\"").append(bill ? " selected" : "").append(">Bill</option>");
        body.append("</select></label>");
        body.append("<label>Campaign <input name=\"campaign\" required maxlength=\"40\" value=\"").append(esc(row.campaign())).append("\"></label>");
        body.append("<label>Placement name <input name=\"label\" required maxlength=\"80\" value=\"").append(esc(row.label())).append("\"></label>");
        body.append("<button type=\"submit\">Reassign</button></form></li>");
      }
      body.append("</ul>");
    }
    body.append("</section></main>");
    return layout("QR placements", body.toString());
  }

  static String suggestions(Company company, MenuConsultant.Draft draft, String error) {
    StringBuilder rows = new StringBuilder();
    if (draft.abstain()) {
      rows.append("<p>").append(esc(draft.reason())).append("</p>");
    } else {
      rows.append("<ul>");
      for (MenuConsultant.Suggestion suggestion : draft.suggestions()) {
        rows.append("<li><b>")
            .append(esc(suggestion.dish()))
            .append("</b> ")
            .append(esc(suggestion.text()))
            .append(" <small>")
            .append(esc(suggestion.metric()))
            .append("</small></li>");
      }
      rows.append("</ul>");
    }
    String body =
        "<header class=\"bar wide\"><a class=\"brand\" href=\"/manage\"><b>"
            + esc(company.name())
            + "</b></a></header><main class=\"wrap\"><section class=\"card\"><p class=\"kicker\">Draft only</p><h1>Menu suggestions</h1><p class=\"lede\">These notes stay on this page. Nothing is published from here.</p>"
            + error(error)
            + rows
            + "</section></main>";
    return layout("Menu suggestions", body);
  }

  static String weekly(Company company, java.util.Map<String, Object> report, String error) {
    StringBuilder items = new StringBuilder();
    Object rawItems = report.get("itemOpens");
    if (rawItems instanceof List<?> list) {
      for (Object item : list) {
        if (!(item instanceof java.util.Map<?, ?> row)) continue;
        items.append("<li>")
            .append(esc(String.valueOf(row.get("itemId"))))
            .append(" · ")
            .append(esc(String.valueOf(row.get("opens"))))
            .append(" opens</li>");
      }
    }
    if (items.isEmpty()) items.append("<li>No item opens this week.</li>");
    StringBuilder codes = new StringBuilder();
    Object rawCodes = report.get("placements");
    if (rawCodes instanceof List<?> list) {
      for (Object item : list) {
        if (!(item instanceof java.util.Map<?, ?> row)) continue;
        codes.append("<li>")
            .append(esc(String.valueOf(row.get("label"))))
            .append(" · ")
            .append(esc(String.valueOf(row.get("placementId"))))
            .append(" · ")
            .append(esc(String.valueOf(row.get("opens"))))
            .append(" opens · ")
            .append(esc(String.valueOf(row.get("actions"))))
            .append(" actions · ")
            .append(esc(String.valueOf(row.get("health"))))
            .append("</li>");
      }
    }
    if (codes.isEmpty()) codes.append("<li>No placement codes.</li>");
    String slug = company.slug();
    return layout(
        "Weekly menu report",
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Weekly report</p>
            <h1>Menu engagement</h1>
            <p class="lede">%s to %s. Qualified actions: %s. A quiet code is marked inspect. Inactivity alone is not a fault.</p>
            %s
            <h2>Item opens</h2>
            <ul>%s</ul>
            <h2>Placement health</h2>
            <ul>%s</ul>
            <p class="links"><a href="/api/analytics/weekly/export?company=%s&amp;format=pdf">Download PDF</a> · <a href="/api/analytics/weekly/export?company=%s&amp;format=xlsx">Download spreadsheet</a></p>
            <p><a href="/manage/placements?slug=%s">Back</a></p>
          </section>
        </main>
        """
            .formatted(
                esc(String.valueOf(report.getOrDefault("from", ""))),
                esc(String.valueOf(report.getOrDefault("to", ""))),
                esc(String.valueOf(report.getOrDefault("qualifiedActions", "0"))),
                error == null || error.isBlank() ? "" : "<p class=\"error\">" + esc(error) + "</p>",
                items,
                codes,
                esc(slug),
                esc(slug),
                esc(slug)));
  }

  static String placementReport(
      Company company,
      java.util.Map<String, Object> report,
      int days,
      String from,
      String to,
      String campaign,
      String placement,
      String error) {
    String chosen = UiCatalog.lang(company == null ? "en" : company.locale());
    StringBuilder rows = new StringBuilder();
    Object rawRows = report.get("rows");
    if (rawRows instanceof List<?> list) {
      for (Object item : list) {
        if (!(item instanceof java.util.Map<?, ?> row)) continue;
        Object rate = row.get("actionRate");
        String rateText =
            rate == null
                ? UiCatalog.text(chosen, "report.none")
                : String.format(java.util.Locale.ROOT, "%.0f%%", ((Number) rate).doubleValue() * 100);
        rows.append("<tr><td>")
            .append(esc(String.valueOf(row.get("label"))))
            .append("</td><td>")
            .append(esc(String.valueOf(row.get("campaign"))))
            .append("</td><td>")
            .append(esc(String.valueOf(row.get("placementId"))))
            .append("</td><td>")
            .append(esc(String.valueOf(row.get("opens"))))
            .append("</td><td>")
            .append(esc(String.valueOf(row.get("actions"))))
            .append("</td><td>")
            .append(esc(rateText))
            .append("</td></tr>");
      }
    }
    if (rows.isEmpty()) {
      rows.append("<tr><td colspan=\"6\">").append(esc(UiCatalog.text(chosen, "report.empty"))).append("</td></tr>");
    }
    Object totalRate = report.get("actionRate");
    String totalRateText =
        totalRate == null
            ? UiCatalog.text(chosen, "report.none")
            : String.format(java.util.Locale.ROOT, "%.0f%%", ((Number) totalRate).doubleValue() * 100);
    String body =
        """
        <header class="bar wide">
          <a class="brand" href="/manage/placements?slug=%s"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
        </header>
        <main class="wrap wide">
          <section class="card">
            <p class="kicker">%s</p>
            <h1>%s</h1>
            <p class="lede">%s An action is not a purchase or a posted review. The action rate is actions divided by opens. A placement with zero opens has no rate.</p>
            %s
            <form method="get" action="/manage/placements/report">
              <input type="hidden" name="slug" value="%s">
              <label>Days <input name="days" type="number" min="1" max="90" value="%s"></label>
              <label>From <input name="from" type="date" value="%s"></label>
              <label>To <input name="to" type="date" value="%s"></label>
              <label>Campaign <input name="campaign" maxlength="40" value="%s"></label>
              <label>Placement <input name="placement" maxlength="40" value="%s" placeholder="code, unknown, or legacy"></label>
              <button type="submit">Compare</button>
            </form>
            <p>Opens %s · Actions %s · Action rate %s · Raw events %s</p>
            <p class="hint report-scroll-hint">Scroll the table sideways to see opens, actions, and the rate.</p>
            <div class="report-table">
            <table>
              <thead><tr><th>Placement</th><th>Campaign</th><th>Code</th><th>Opens</th><th>Actions</th><th>Action rate</th></tr></thead>
              <tbody>%s</tbody>
            </table>
            </div>
          </section>
        </main>
        """
            .formatted(
                esc(company.slug()),
                esc(company.name()),
                esc(UiCatalog.text(chosen, "report.kicker")),
                esc(UiCatalog.text(chosen, "report.title")),
                esc(UiCatalog.text(chosen, "report.lede")),
                error(error),
                esc(company.slug()),
                days,
                esc(from),
                esc(to),
                esc(campaign),
                esc(placement),
                esc(String.valueOf(report.getOrDefault("opens", 0))),
                esc(String.valueOf(report.getOrDefault("actions", 0))),
                esc(totalRateText),
                esc(String.valueOf(report.getOrDefault("rawEvents", 0))),
                rows);
    return layout(UiCatalog.text(chosen, "report.title"), body, "", chosen);
  }

  static String passport(
      String csrf, Company company, List<CatalogClient.PassportItem> items, String error, String saved) {
    StringBuilder rows = new StringBuilder();
    for (CatalogClient.PassportItem item : items) {
      rows.append("<li><b>")
          .append(esc(item.name()))
          .append("</b><form method=\"post\" action=\"/manage/passport\">")
          .append("<input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(company.slug()))
          .append("\"><input type=\"hidden\" name=\"itemId\" value=\"")
          .append(esc(item.id()))
          .append("\"><label>English name <input name=\"englishName\" value=\"")
          .append(esc(item.englishName()))
          .append("\"></label><label><input type=\"checkbox\" name=\"approved\" value=\"true\"")
          .append(item.approved() ? " checked" : "")
          .append("> Approved</label><label>Gluten <select name=\"gluten\">")
          .append(option("unknown", "Not confirmed", item.gluten()))
          .append(option("contains", "Contains", item.gluten()))
          .append(option("absent", "Confirmed absent", item.gluten()))
          .append("</select></label><label>Supplier <input name=\"supplier\" value=\"")
          .append(esc(item.supplier() == null ? "" : item.supplier()))
          .append("\"></label><label>Place <input name=\"place\" value=\"")
          .append(esc(item.place() == null ? "" : item.place()))
          .append("\"></label><label>Expires <input name=\"expires\" value=\"")
          .append(esc(item.expires() == null ? "" : item.expires()))
          .append("\"></label><label><input type=\"checkbox\" name=\"originApproved\" value=\"true\"")
          .append(item.originApproved() ? " checked" : "")
          .append("> Origin approved</label><button type=\"submit\">Save</button></form></li>");
    }
    if (rows.isEmpty()) rows.append("<li>No menu items yet.</li>");
    String body =
        """
        <header class="bar wide">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>%s</nav>
        </header>
        <main class="wrap wide">
          <section class="card">
            <p class="kicker">Dish details</p>
            <h1>Passport</h1>
            <p class="lede">An English name stays private until you approve it. Not confirmed never means the dish is free from that allergen.</p>
            %s
            %s
            <ul class="plain">%s</ul>
          </section>
        </main>
        """
            .formatted(
                esc(company.name()),
                signOut(csrf),
                error(error),
                saved == null || saved.isBlank() ? "" : "<p class=\"ok\">" + esc(saved) + "</p>",
                rows);
    return layout("Passport", body);
  }

  private static String option(String value, String label, String current) {
    return "<option value=\"" + value + "\"" + (value.equals(current) ? " selected" : "") + ">" + label + "</option>";
  }

  static String availability(
      String csrf, Company company, List<CatalogClient.MenuItem> items, String error, String saved) {
    StringBuilder rows = new StringBuilder();
    for (CatalogClient.MenuItem item : items) {
      rows.append("<li><b>")
          .append(esc(item.name()))
          .append("</b>")
          .append(item.available() ? "" : " · sold out")
          .append("<form method=\"post\" action=\"/manage/availability\">")
          .append("<input type=\"hidden\" name=\"csrf\" value=\"")
          .append(esc(csrf))
          .append("\">")
          .append("<input type=\"hidden\" name=\"slug\" value=\"")
          .append(esc(company.slug()))
          .append("\">")
          .append("<input type=\"hidden\" name=\"itemId\" value=\"")
          .append(esc(item.id()))
          .append("\">")
          .append("<input type=\"hidden\" name=\"available\" value=\"")
          .append(item.available() ? "false" : "true")
          .append("\">")
          .append("<button type=\"submit\">")
          .append(item.available() ? "Mark sold out" : "Mark available")
          .append("</button></form></li>");
    }
    if (rows.isEmpty()) rows.append("<li>No menu items yet.</li>");
    String body =
        """
        <header class="bar wide">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>%s</nav>
        </header>
        <main class="wrap wide">
          <section class="card">
            <p class="kicker">During service</p>
            <h1>Sold out</h1>
            <p class="lede">One tap marks an item sold out on the guest card and the public page. Another location stays unchanged. An unpublished price draft stays private.</p>
            %s
            %s
            <ul class="plain">%s</ul>
          </section>
        </main>
        """
            .formatted(
                esc(company.name()),
                signOut(csrf),
                error(error),
                saved == null || saved.isBlank() ? "" : "<p class=\"ok\">" + esc(saved) + "</p>",
                rows);
    return layout("Sold out", body);
  }

  static String assist(String csrf, Company company, List<InboxStore.Row> requests, String notice) {
    StringBuilder rows = new StringBuilder();
    boolean retry = false;
    if (requests == null || requests.isEmpty()) {
      rows.append("<li>No open requests.</li>");
    } else {
      for (InboxStore.Row request : requests) {
        if (!request.resolved() && !"delivered".equals(request.notifyState())) retry = true;
        String assignee = request.assignee() == null || request.assignee().isBlank() ? "Unassigned" : request.assignee();
        rows.append("<li><p>")
            .append(esc(request.kind()))
            .append(" · ")
            .append(esc(request.placementId()))
            .append(" · ")
            .append(esc(assignee))
            .append(request.acknowledged() ? " · Acknowledged" : "")
            .append(request.escalatedAt() != null ? " · Escalated" : "")
            .append(request.resolved() ? " · Resolved" : "")
            .append(" · Notice ")
            .append(esc(request.notifyState()))
            .append("</p>");
        if (request.receiptToken() != null && !request.receiptToken().isBlank()) {
          rows.append("<p><a href=\"/manage/receipt?token=")
              .append(esc(request.receiptToken()))
              .append("\">Guest receipt</a></p>");
        }
        if (!request.resolved() && (request.assignee() == null || request.assignee().isBlank())) {
          rows.append("<form method=\"post\" action=\"/manage/assist/claim\">")
              .append("<input type=\"hidden\" name=\"csrf\" value=\"")
              .append(esc(csrf))
              .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
              .append(esc(company.slug()))
              .append("\"><input type=\"hidden\" name=\"requestId\" value=\"")
              .append(esc(request.requestId()))
              .append("\"><button type=\"submit\">Claim</button></form>");
        }
        if (!request.resolved() && !request.acknowledged()) {
          rows.append("<form method=\"post\" action=\"/manage/assist/ack\">")
              .append("<input type=\"hidden\" name=\"csrf\" value=\"")
              .append(esc(csrf))
              .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
              .append(esc(company.slug()))
              .append("\"><input type=\"hidden\" name=\"requestId\" value=\"")
              .append(esc(request.requestId()))
              .append("\"><button type=\"submit\">Acknowledge</button></form>");
        }
        if (!request.resolved()) {
          rows.append("<form method=\"post\" action=\"/manage/assist/resolve\">")
              .append("<input type=\"hidden\" name=\"csrf\" value=\"")
              .append(esc(csrf))
              .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
              .append(esc(company.slug()))
              .append("\"><input type=\"hidden\" name=\"requestId\" value=\"")
              .append(esc(request.requestId()))
              .append("\"><button type=\"submit\">Resolve</button></form>");
        }
        rows.append("</li>");
      }
    }
    String retryForm =
        retry
            ? "<form method=\"post\" action=\"/manage/assist/retry\"><input type=\"hidden\" name=\"csrf\" value=\""
                + esc(csrf)
                + "\"><input type=\"hidden\" name=\"slug\" value=\""
                + esc(company.slug())
                + "\"><button type=\"submit\">Retry notice</button></form>"
            : "";
    String body =
        """
        <header class="bar">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>%s</nav>
        </header>
        <main class="wrap">
          <section class="card">
            <p class="kicker">Table requests</p>
            <h1>Inbox</h1>
            <p class="lede">Requests from this location only. One person can claim each request.</p>
            %s
            <ul class="plain">%s</ul>
            %s
          </section>
        </main>
        """
            .formatted(
                esc(company.name()),
                signOut(csrf),
                notice == null || notice.isBlank() ? "" : "<p class=\"error\">" + esc(notice) + "</p>",
                rows,
                retryForm);
    return layout("Inbox", body);
  }

  static String handover(
      String csrf,
      Company company,
      List<HandoverStore.Note> notes,
      List<InboxStore.Row> openRequests,
      List<InboxStore.Row> knownRequests,
      String error,
      String draft) {
    StringBuilder requestOptions = new StringBuilder("<option value=\"\">No linked request</option>");
    if (openRequests != null) {
      for (InboxStore.Row request : openRequests) {
        requestOptions
            .append("<option value=\"")
            .append(esc(request.requestId()))
            .append("\">")
            .append(esc(request.kind()))
            .append(" · ")
            .append(esc(request.placementId()))
            .append("</option>");
      }
    }
    StringBuilder rows = new StringBuilder();
    StringBuilder closed = new StringBuilder();
    int openCount = 0;
    if (notes != null) {
      for (HandoverStore.Note note : notes) {
        StringBuilder target = note.resolved() ? closed : rows;
        if (!note.resolved()) openCount++;
        target.append("<li><p>")
            .append(esc(note.category()))
            .append(" · ")
            .append(esc(note.responsibility()));
        if (note.acknowledgedAt() != null) {
          target.append(" · Acknowledged");
          if (note.acknowledgedBy() != null && !note.acknowledgedBy().isBlank()) {
            target.append(" by ").append(esc(note.acknowledgedBy()));
          }
        }
        if (note.resolved()) target.append(" · Resolved");
        target.append("</p><p>").append(esc(note.body())).append("</p>");
        if (note.requestId() != null && !note.requestId().isBlank()) {
          target.append("<p>Linked request ").append(esc(requestLabel(knownRequests, note.requestId()))).append("</p>");
        }
        target.append("<p>").append(esc(note.authorEmail())).append("</p>");
        if (!note.resolved() && note.acknowledgedAt() == null) {
          target.append("<form method=\"post\" action=\"/manage/handover/ack\">")
              .append("<input type=\"hidden\" name=\"csrf\" value=\"")
              .append(esc(csrf))
              .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
              .append(esc(company.slug()))
              .append("\"><input type=\"hidden\" name=\"noteId\" value=\"")
              .append(note.id())
              .append("\"><button type=\"submit\">Acknowledge</button></form>");
        }
        if (!note.resolved()) {
          target.append("<form method=\"post\" action=\"/manage/handover/resolve\">")
              .append("<input type=\"hidden\" name=\"csrf\" value=\"")
              .append(esc(csrf))
              .append("\"><input type=\"hidden\" name=\"slug\" value=\"")
              .append(esc(company.slug()))
              .append("\"><input type=\"hidden\" name=\"noteId\" value=\"")
              .append(note.id())
              .append("\"><button type=\"submit\">Resolve</button></form>");
        }
        target.append("</li>");
      }
    }
    if (openCount == 0) rows.append("<li>No open handover notes.</li>");
    String body =
        """
        <header class="bar">
          <a class="brand" href="/manage"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>%s</nav>
        </header>
        <main class="wrap">
          <section class="card">
            <p class="kicker">This location only</p>
            <h1>Handover</h1>
            <p class="lede">Unresolved notes stay for the next shift until they are resolved. Acknowledge a note with one tap.</p>
            %s
            <form method="post" action="/manage/handover">
              <input type="hidden" name="csrf" value="%s">
              <input type="hidden" name="slug" value="%s">
              <label>Category
                <select name="category" required>
                  <option value="service">Service</option>
                  <option value="stock">Stock</option>
                  <option value="equipment">Equipment</option>
                  <option value="other">Other</option>
                </select>
              </label>
              <label>Responsible <input name="responsibility" maxlength="80" required></label>
              <label>Note <input name="body" maxlength="280" value="%s" required></label>
              <label>Open request <select name="requestId">%s</select></label>
              <button type="submit">Save note</button>
            </form>
            <h2>Open notes</h2>
            <ul class="plain">%s</ul>
            %s
          </section>
        </main>
        """
            .formatted(
                esc(company.name()),
                signOut(csrf),
                error(error),
                esc(csrf),
                esc(company.slug()),
                esc(draft == null ? "" : draft),
                requestOptions,
                rows,
                closed.isEmpty() ? "" : "<h2>Closed notes</h2><ul class=\"plain\">" + closed + "</ul>");
    return layout("Handover", body);
  }

  private static String requestLabel(List<InboxStore.Row> requests, String requestId) {
    if (requests != null) {
      for (InboxStore.Row request : requests) {
        if (requestId.equals(request.requestId())) {
          return request.kind() + " · " + request.placementId();
        }
      }
    }
    return requestId;
  }

  static String receipt(InboxStore.Receipt receipt) {
    String state = receipt.resolved() ? "Resolved" : receipt.acknowledged() ? "Acknowledged" : "Received";
    if (receipt.escalated() && !receipt.resolved()) state = state + ". This request is overdue.";
    String body =
        """
        <main class="wrap">
          <section class="card">
            <p class="kicker">Your request</p>
            <h1>Receipt</h1>
            <p class="lede">%s</p>
            <p>%s</p>
          </section>
        </main>
        """
            .formatted(esc(receipt.kind()), esc(state));
    return layout("Receipt", body);
  }

  static String printCards(String csrf, Company company, List<PrintCard> cards) {
    StringBuilder body = new StringBuilder();
    body.append("""
        <header class="bar wide">
          <a class="brand" href="/manage/placements?slug=%s"><img src="/img/logos/orbit-scan-cafe.jpg" alt="" width="32" height="32"><b>%s</b></a>
          <nav>%s</nav>
        </header>
        <main class="wrap wide">
          <section class="card">
            <p class="kicker">This location only</p>
            <h1>Print cards</h1>
            <p class="lede">These cards belong to %s. A card from another business is not included.</p>
        """
            .formatted(esc(company.slug()), esc(company.name()), signOut(csrf), esc(company.name())));
    for (PrintCard card : cards) {
      body.append("<article class=\"print-card\"><h2>")
          .append(esc(card.label()))
          .append("</h2><p>")
          .append(esc(card.campaign()))
          .append("</p>")
          .append(card.svg())
          .append("<p class=\"fallback\">")
          .append(esc(card.url()))
          .append("</p><p class=\"links\"><a href=\"/manage/placements/")
          .append(esc(card.id()))
          .append("/card.svg?slug=")
          .append(esc(company.slug()))
          .append("\">Download SVG</a> <a href=\"/manage/placements/")
          .append(esc(card.id()))
          .append("/card.png?slug=")
          .append(esc(company.slug()))
          .append("\">Download PNG</a></p></article>");
    }
    body.append("</section></main>");
    return layout("Print cards", body.toString());
  }

  record PrintCard(String id, String label, String campaign, String url, String svg) {}

  private static String signOut(String csrf) {
    return "<form method=\"post\" action=\"/manage/logout\"><input type=\"hidden\" name=\"csrf\" value=\""
        + esc(csrf)
        + "\"><button type=\"submit\" class=\"text\">Sign out</button></form>";
  }

  private static String error(String message) {
    if (message == null || message.isBlank()) return "";
    return "<p class=\"error\">" + esc(message) + "</p>";
  }

  private static String layout(String title, String body) {
    return layout(title, body, "");
  }

  private static String layout(String title, String body, String extra) {
    return layout(title, body, extra, "en");
  }

  private static String layout(String title, String body, String extra, String lang) {
    return """
        <!DOCTYPE html>
        <html lang="%s">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1">
          <meta name="robots" content="noindex">
          <meta name="theme-color" content="#8b6914">
          <title>%s</title>
          <link rel="preconnect" href="https://fonts.googleapis.com">
          <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
          <link href="https://fonts.googleapis.com/css2?family=Bricolage+Grotesque:opsz,wght@12..96,600;12..96,700&amp;family=Figtree:wght@400;500;600;700;800&amp;display=swap" rel="stylesheet">
          <link rel="stylesheet" href="/manage.css?v=5">
        </head>
        <body>
        %s
        %s
        </body>
        </html>
        """
        .formatted(esc(UiCatalog.lang(lang)), esc(title), body, extra);
  }

  private static String esc(String value) {
    if (value == null) return "";
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;");
  }

  record BusinessRow(String slug, String name, String detail, String email) {}
}
