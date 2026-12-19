package qr.content;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Imports seed brand JS files into SQL when a company row exists without a document (QR-16/17).
 * Does not overwrite an existing SQL document — redeploy preserves price changes.
 */
@Component
@Order(2)
public class BrandImport implements ApplicationRunner {
  private static final Logger log = LoggerFactory.getLogger(BrandImport.class);

  private final CompanyRepository companies;
  private final BrandDocumentRepository documents;
  private final BrandPublisher publisher;

  public BrandImport(
      CompanyRepository companies, BrandDocumentRepository documents, BrandPublisher publisher) {
    this.companies = companies;
    this.documents = documents;
    this.publisher = publisher;
  }

  @Override
  public void run(ApplicationArguments args) {
    importMissing();
    refreshLiveBrands();
  }

  /** Guest cards load brands/{slug}.js from the publish tree after SQL became the source of truth. */
  public void refreshLiveBrands() {
    for (Company company : companies.list()) {
      documents
          .findBySlug(company.slug())
          .ifPresent(
              document -> {
                try {
                  publisher.writeLiveBrand(document.slug(), document.documentJson());
                } catch (Exception error) {
                  log.warn("Could not refresh guest brand file for {}", company.slug(), error);
                }
              });
    }
  }

  public List<String> importMissing() {
    List<String> imported = new ArrayList<>();
    for (Company company : companies.list()) {
      if (documents.findBySlug(company.slug()).isPresent()) continue;
      if (!publisher.seedExists(company.slug())) {
        log.warn("Company {} has no SQL document and no seed brand file", company.slug());
        continue;
      }
      try {
        String json = publisher.readSeedBrandJson(company.slug());
        documents.insert(company.id(), company.slug(), json, 1L, 0L);
        String warning =
            publisher.publishDocument(
                company.slug(), json, "Imported " + company.slug() + " but public page was not rebuilt.");
        if (warning.isBlank()) {
          documents.markLive(company.slug(), 1L);
        } else {
          log.warn(warning);
        }
        imported.add(company.slug());
        log.info("Imported brand document for {}", company.slug());
      } catch (IOException | RuntimeException error) {
        log.warn("Could not import brand {}", company.slug(), error);
      }
    }
    return imported;
  }
}
