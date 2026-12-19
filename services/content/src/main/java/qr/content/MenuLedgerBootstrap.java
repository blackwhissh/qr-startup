package qr.content;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * After import, fill missing menu IDs and seed the revision ledger from the current SQL document
 * without bumping the live revision (QR-27).
 */
@Component
@Order(3)
public class MenuLedgerBootstrap implements ApplicationRunner {
  private static final Logger log = LoggerFactory.getLogger(MenuLedgerBootstrap.class);

  private final CompanyRepository companies;
  private final BrandDocumentRepository documents;
  private final BrandRevisionRepository revisions;
  private final BrandPublisher publisher;

  public MenuLedgerBootstrap(
      CompanyRepository companies,
      BrandDocumentRepository documents,
      BrandRevisionRepository revisions,
      BrandPublisher publisher) {
    this.companies = companies;
    this.documents = documents;
    this.revisions = revisions;
    this.publisher = publisher;
  }

  @Override
  public void run(ApplicationArguments args) {
    backfill();
  }

  public void backfill() {
    for (Company company : companies.list()) {
      documents
          .findBySlug(company.slug())
          .ifPresent(
              document -> {
                try {
                  String json = MenuIds.ensure(document.documentJson());
                  if (!json.equals(document.documentJson())) {
                    documents.replaceJsonKeepRevision(document.slug(), json, document.revision());
                    String warning =
                        publisher.publishDocument(
                            document.slug(), json, "Assigned menu IDs, but the public page was not rebuilt.");
                    if (warning.isBlank()) documents.markLive(document.slug(), document.revision());
                  }
                  revisions.record(document.slug(), document.revision(), json, "import");
                } catch (RuntimeException error) {
                  log.warn("Could not backfill menu ledger for {}", company.slug(), error);
                }
              });
    }
  }
}
