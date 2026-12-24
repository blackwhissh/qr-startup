package qr.desk;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Versioned desk schema upgrades. Current baseline is {@link #CURRENT_VERSION}.
 *
 * <p>Empty and legacy (pre-{@code schema_meta}) databases adopt the current version. Unknown newer
 * versions fail before any schema writes. Version 2 adds {@code create_requests} for recoverable
 * company creation (QR-18). Version 3 maps legacy owners to locations (QR-32).
 * Version 4 adds invitations, session revocation, and an audit trail (QR-33).
 */
@Component
@Order(0)
public class SchemaMigrator implements ApplicationRunner {
  public static final int CURRENT_VERSION = 35;

  private final JdbcTemplate jdbc;

  public SchemaMigrator(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void run(ApplicationArguments args) {
    upgradeSchema();
  }

  /** Applies versioned upgrades (for startup, tests, and recovery checks). */
  public void upgradeSchema() {
    ensureMetaTable();
    Integer version = readVersion();
    if (version != null && version > CURRENT_VERSION) {
      throw new IllegalStateException(
          "Unknown desk schema version "
              + version
              + " (supported max "
              + CURRENT_VERSION
              + "); refusing writes");
    }
    if (version != null && version == CURRENT_VERSION) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      ensureRosterTables();
      ensureRushTable();
      ensureOfferTable();
      ensureNetworkTable();
      ensureBillCheckTables();
      ensureLoyaltyTables();
      ensureSampleMetricTables();
      return;
    }

    int from = version == null ? 0 : version;
    for (int next = from + 1; next <= CURRENT_VERSION; next++) {
      applyUpgrade(next);
      writeVersion(next);
    }
  }

  private void applyUpgrade(int targetVersion) {
    if (targetVersion == 1) {
      ensureAccountsTable();
      return;
    }
    if (targetVersion == 2) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      return;
    }
    if (targetVersion == 3) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      return;
    }
    if (targetVersion == 4) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      return;
    }
    if (targetVersion == 5) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecovery();
      return;
    }
    if (targetVersion == 6) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      return;
    }
    if (targetVersion == 7) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      return;
    }
    if (targetVersion == 8) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      return;
    }
    if (targetVersion == 9) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      return;
    }
    if (targetVersion == 10) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      return;
    }
    if (targetVersion == 11) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      return;
    }
    if (targetVersion == 12) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      return;
    }
    if (targetVersion == 13) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      return;
    }
    if (targetVersion == 14) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      return;
    }
    if (targetVersion == 15) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      return;
    }
    if (targetVersion == 16) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      return;
    }
    if (targetVersion == 17) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      return;
    }
    if (targetVersion == 18) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      return;
    }
    if (targetVersion == 19) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      return;
    }
    if (targetVersion == 20) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      return;
    }
    if (targetVersion == 21) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      return;
    }
    if (targetVersion == 22) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      return;
    }
    if (targetVersion == 23) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      return;
    }
    if (targetVersion == 24) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      return;
    }
    if (targetVersion == 25) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      return;
    }
    if (targetVersion == 26) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      return;
    }
    if (targetVersion == 27) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      return;
    }
    if (targetVersion == 28) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      return;
    }
    if (targetVersion == 29) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      ensureRosterTables();
      return;
    }
    if (targetVersion == 30) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      ensureRosterTables();
      ensureRushTable();
      return;
    }
    if (targetVersion == 31) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      ensureRosterTables();
      ensureRushTable();
      ensureOfferTable();
      return;
    }
    if (targetVersion == 32) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      ensureRosterTables();
      ensureRushTable();
      ensureOfferTable();
      ensureNetworkTable();
      return;
    }
    if (targetVersion == 33) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      ensureRosterTables();
      ensureRushTable();
      ensureOfferTable();
      ensureNetworkTable();
      ensureBillCheckTables();
      return;
    }
    if (targetVersion == 34) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      ensureRosterTables();
      ensureRushTable();
      ensureOfferTable();
      ensureNetworkTable();
      ensureBillCheckTables();
      ensureLoyaltyTables();
      return;
    }
    if (targetVersion == 35) {
      ensureAccountsTable();
      ensureCreateRequestsTable();
      ensureMembershipTables();
      backfillLegacyOwners();
      ensureInviteTables();
      ensureRecoveryTables();
      ensureInboxTable();
      ensureCommitmentColumns();
      ensureHandoverTable();
      ensureCarryColumns();
      ensurePlanTable();
      backfillPilotPlans();
      ensureSubscriptionColumns();
      ensureSubscriptionEvents();
      ensureInvoiceTable();
      ensureInvoiceInterval();
      ensureOnboardingTable();
      ensureAccountCloseTables();
      ensureReputationTables();
      ensureKnowledgeTable();
      ensureChecklistTables();
      ensureEquipmentTables();
      ensureContinuityTables();
      ensureQueueTable();
      ensureSupplierTables();
      ensureRecipeTable();
      ensurePosTable();
      ensureWasteTable();
      ensureGroupTables();
      ensurePromotionTables();
      ensureReplyState();
      ensureRosterTables();
      ensureRushTable();
      ensureOfferTable();
      ensureNetworkTable();
      ensureBillCheckTables();
      ensureLoyaltyTables();
      ensureSampleMetricTables();
      return;
    }
    throw new IllegalStateException("No desk upgrade path to version " + targetVersion);
  }

  private void ensureSampleMetricTables() {
    jdbc.execute(
        """
        create table if not exists sample_response_events (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          shift_label varchar(40) not null,
          on_time boolean not null,
          missed boolean not null,
          sample boolean not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists sample_retention (
          slug varchar(40) not null,
          venue_label varchar(80) not null,
          handovers int not null,
          acknowledged int not null,
          renewals int not null,
          support_minutes int not null,
          sample boolean not null,
          primary key (slug, venue_label)
        )
        """);
    jdbc.execute(
        """
        create table if not exists sample_review_reads (
          slug varchar(40) primary key,
          listing_id varchar(80) not null,
          sync_id varchar(80) not null,
          freshness varchar(40) not null,
          revoked_stopped boolean not null,
          sample boolean not null
        )
        """);
  }

  private void ensureLoyaltyTables() {
    jdbc.execute(
        """
        create table if not exists loyalty_wallets (
          token varchar(32) primary key,
          slug varchar(40) not null,
          visits int not null,
          redeemed boolean not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists loyalty_days (
          token varchar(32) not null,
          visit_day varchar(16) not null,
          primary key (token, visit_day)
        )
        """);
    jdbc.execute(
        """
        create table if not exists loyalty_samples (
          slug varchar(40) not null,
          venue_label varchar(80) not null,
          reward_cost_cents int not null,
          margin_cents int not null,
          primary key (slug, venue_label)
        )
        """);
  }

  private void ensureBillCheckTables() {
    jdbc.execute(
        """
        create table if not exists bill_receipts (
          code varchar(32) primary key,
          slug varchar(40) not null,
          item varchar(80) not null,
          charged_cents int not null,
          published_cents int not null,
          corrected boolean not null,
          sample boolean not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists bill_disputes (
          id bigint generated by default as identity primary key,
          code varchar(32) not null,
          slug varchar(40) not null,
          note varchar(200) not null,
          status varchar(16) not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists bill_exposure (
          slug varchar(40) primary key,
          exposed boolean not null
        )
        """);
  }

  private void ensureNetworkTable() {
    jdbc.execute(
        """
        create table if not exists network_listings (
          slug varchar(40) primary key,
          public_name varchar(120) not null,
          opted_in boolean not null,
          sample boolean not null
        )
        """);
  }

  private void ensureOfferTable() {
    jdbc.execute(
        """
        create table if not exists surplus_offers (
          slug varchar(40) primary key,
          title varchar(120) not null,
          price_cents int not null,
          cost_cents int not null,
          safety_reviewed boolean not null,
          cancelled boolean not null,
          claims int not null,
          cancellations int not null,
          sample boolean not null
        )
        """);
  }

  private void ensureRushTable() {
    jdbc.execute(
        """
        create table if not exists rush_samples (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          week_no int not null,
          weekday int not null,
          hour_no int not null,
          covers int not null,
          sample boolean not null
        )
        """);
  }

  private void ensureRosterTables() {
    jdbc.execute(
        """
        create table if not exists roster_shifts (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          staff_label varchar(40) not null,
          day_label varchar(16) not null,
          start_hour int not null,
          end_hour int not null,
          sample boolean not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists roster_swaps (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          shift_id bigint not null,
          replacement varchar(40) not null,
          status varchar(16) not null
        )
        """);
  }

  private void ensureReplyState() {
    jdbc.execute(
        """
        create table if not exists review_reply_state (
          slug varchar(40) not null,
          review_id varchar(128) not null,
          approved_body varchar(2000) not null,
          posted_body varchar(2000) not null,
          primary key (slug, review_id)
        )
        """);
  }

  private void ensurePromotionTables() {
    jdbc.execute(
        """
        create table if not exists promotions (
          slug varchar(40) primary key,
          title varchar(120) not null,
          offer varchar(200) not null,
          ends_at bigint not null,
          fallback varchar(200) not null,
          campaign varchar(80) not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists promotion_actions (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          placement varchar(40) not null,
          created_at bigint not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists promotion_codes (
          code varchar(32) primary key,
          slug varchar(40) not null,
          placement varchar(40) not null,
          redeemed boolean not null
        )
        """);
  }

  private void ensureGroupTables() {
    jdbc.execute(
        """
        create table if not exists group_boards (
          token varchar(32) primary key,
          slug varchar(40) not null,
          status varchar(16) not null,
          expires_at bigint not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists group_votes (
          token varchar(32) not null,
          voter varchar(64) not null,
          dish_id varchar(40) not null,
          primary key (token, voter)
        )
        """);
  }

  private void ensureWasteTable() {
    jdbc.execute(
        """
        create table if not exists waste_entries (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          ingredient varchar(80) not null,
          quantity varchar(24) not null,
          unit varchar(16) not null,
          action varchar(16) not null
        )
        """);
  }

  private void ensurePosTable() {
    jdbc.execute(
        """
        create table if not exists pos_receipts (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          receipt_key varchar(240) not null,
          receipt_id varchar(80) not null,
          occurred_at varchar(40) not null,
          item_id varchar(40) not null,
          quantity varchar(24) not null,
          amount varchar(24) not null,
          kind varchar(16) not null,
          discount varchar(24) not null,
          refund varchar(24) not null,
          status varchar(16) not null,
          raw varchar(400) not null,
          unique (slug, receipt_key)
        )
        """);
  }

  private void ensureRecipeTable() {
    jdbc.execute(
        """
        create table if not exists recipe_lines (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          dish_id varchar(40) not null,
          dish_name varchar(80) not null,
          ingredient varchar(80) not null,
          quantity varchar(24) not null,
          unit varchar(16) not null,
          status varchar(16) not null,
          approved_on varchar(10)
        )
        """);
  }

  private void ensureSupplierTables() {
    jdbc.execute(
        """
        create table if not exists supplier_imports (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          fingerprint varchar(64) not null,
          source varchar(300) not null,
          imported_at bigint not null,
          unique (slug, fingerprint)
        )
        """);
    jdbc.execute(
        """
        create table if not exists supplier_lines (
          id bigint generated by default as identity primary key,
          import_id bigint not null,
          slug varchar(40) not null,
          item varchar(80) not null,
          quantity varchar(24) not null,
          unit varchar(24) not null,
          amount varchar(24) not null,
          source varchar(300) not null,
          status varchar(16) not null,
          base_unit varchar(8),
          base_quantity varchar(24),
          unit_price varchar(24)
        )
        """);
  }

  private void ensureQueueTable() {
    jdbc.execute(
        """
        create table if not exists queue_tokens (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          token varchar(64) not null unique,
          state varchar(16) not null,
          created_at bigint not null,
          closed_at bigint
        )
        """);
  }

  private void ensureContinuityTables() {
    jdbc.execute(
        """
        create table if not exists continuity_procedures (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          title varchar(120) not null,
          body varchar(1000) not null,
          fallback varchar(160) not null,
          audience varchar(16) not null,
          status varchar(16) not null,
          version int not null,
          updated_at bigint not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists continuity_acks (
          procedure_id bigint not null,
          account_id bigint not null,
          slug varchar(40) not null,
          acknowledged_at bigint not null,
          primary key (procedure_id, account_id)
        )
        """);
  }

  private void ensureEquipmentTables() {
    jdbc.execute(
        """
        create table if not exists equipment_labels (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          token varchar(64) not null unique,
          name varchar(80) not null,
          created_at bigint not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists equipment_incidents (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          label_id bigint not null,
          note varchar(280) not null,
          due_at bigint not null,
          resolved boolean not null default false,
          created_at bigint not null,
          resolved_at bigint
        )
        """);
  }

  private void ensureChecklistTables() {
    jdbc.execute(
        """
        create table if not exists shift_checklists (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          local_date varchar(10) not null,
          shift varchar(16) not null,
          created_at bigint not null,
          unique (slug, local_date, shift)
        )
        """);
    jdbc.execute(
        """
        create table if not exists shift_tasks (
          id bigint generated by default as identity primary key,
          checklist_id bigint not null,
          label varchar(160) not null,
          done boolean not null default false,
          carried boolean not null default false,
          origin_task_id bigint
        )
        """);
  }

  private void ensureKnowledgeTable() {
    jdbc.execute(
        """
        create table if not exists knowledge_cards (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null,
          question varchar(240) not null,
          answer varchar(1000) not null,
          source varchar(160) not null,
          status varchar(16) not null,
          expires_at bigint not null,
          version int not null,
          updated_at bigint not null
        )
        """);
  }

  private void ensureReputationTables() {
    jdbc.execute(
        """
        create table if not exists reputation_alerts (
          slug varchar(40) not null,
          review_id varchar(128) not null,
          created_at bigint not null,
          primary key (slug, review_id)
        )
        """);
    jdbc.execute(
        """
        create table if not exists review_drafts (
          slug varchar(40) not null,
          review_id varchar(128) not null,
          body varchar(2000) not null,
          updated_at bigint not null,
          primary key (slug, review_id)
        )
        """);
  }

  private void ensureAccountCloseTables() {
    jdbc.execute("alter table accounts add column if not exists closed boolean default false not null");
    jdbc.execute(
        """
        create table if not exists organization_holds (
          slug varchar(40) primary key,
          reason varchar(160) not null,
          created_at bigint not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists account_closures (
          slug varchar(40) primary key,
          requested_by varchar(200) not null,
          requested_at bigint not null,
          purge_after bigint not null,
          status varchar(16) not null
        )
        """);
  }

  private void ensureOnboardingTable() {
    jdbc.execute(
        """
        create table if not exists onboarding_progress (
          account_id bigint primary key,
          step varchar(16) not null,
          business_type varchar(40),
          business_name varchar(120),
          city varchar(80),
          street varchar(120),
          phone varchar(40),
          description varchar(280),
          menu_note varchar(280),
          hours_note varchar(280),
          request_key varchar(64) not null,
          organization_slug varchar(40),
          updated_at bigint not null
        )
        """);
  }

  private void ensureInvoiceInterval() {
    jdbc.execute("alter table invoices add column if not exists billing_interval varchar(16) default 'monthly' not null");
    jdbc.execute("alter table invoices add column if not exists kind varchar(40) default 'checkout.completed' not null");
  }

  private void ensureInvoiceTable() {
    jdbc.execute(
        """
        create table if not exists invoices (
          id varchar(80) primary key,
          organization_id bigint not null,
          currency varchar(8) not null,
          subtotal bigint not null,
          tax bigint not null,
          total bigint not null,
          tax_name varchar(40) not null,
          status varchar(16) not null,
          issued_at bigint not null
        )
        """);
  }

  private void ensureSubscriptionColumns() {
    jdbc.execute("alter table organization_plans add column if not exists status varchar(16) default 'active' not null");
    jdbc.execute("alter table organization_plans add column if not exists billing_interval varchar(16)");
    jdbc.execute("alter table organization_plans add column if not exists period_end bigint");
    jdbc.execute("alter table organization_plans add column if not exists grace_until bigint");
    jdbc.execute("alter table organization_plans add column if not exists last_event_at bigint");
  }

  private void ensureSubscriptionEvents() {
    jdbc.execute(
        """
        create table if not exists subscription_events (
          event_id varchar(80) primary key,
          organization_id bigint not null,
          kind varchar(40) not null,
          occurred_at bigint not null,
          applied boolean not null
        )
        """);
  }

  private void ensurePlanTable() {
    jdbc.execute(
        """
        create table if not exists organization_plans (
          organization_id bigint primary key,
          plan varchar(16) not null,
          trial_ends_at bigint,
          updated_at bigint not null
        )
        """);
  }

  private void backfillPilotPlans() {
    jdbc.update(
        """
        insert into organization_plans (organization_id, plan, trial_ends_at, updated_at)
        select o.id, 'pilot', null, ?
        from organizations o
        where not exists (
          select 1 from organization_plans p where p.organization_id = o.id
        )
        """,
        System.currentTimeMillis());
  }

  private void ensureCarryColumns() {
    jdbc.execute("alter table handover_notes add column if not exists acknowledged_at bigint");
    jdbc.execute("alter table handover_notes add column if not exists acknowledged_by varchar(200)");
    jdbc.execute("alter table handover_notes add column if not exists resolved boolean default false not null");
  }

  private void ensureHandoverTable() {
    jdbc.execute(
        """
        create table if not exists handover_notes (
          id bigint generated by default as identity primary key,
          location_slug varchar(40) not null,
          category varchar(16) not null,
          responsibility varchar(80) not null,
          body varchar(280) not null,
          request_id varchar(32),
          author_email varchar(200) not null,
          created_at bigint not null
        )
        """);
  }

  private void ensureCommitmentColumns() {
    jdbc.execute("alter table assist_inbox add column if not exists due_at bigint default 0 not null");
    jdbc.execute("alter table assist_inbox add column if not exists escalated_at bigint");
    jdbc.execute("alter table assist_inbox add column if not exists resolved boolean default false not null");
    jdbc.execute("alter table assist_inbox add column if not exists receipt_hash varchar(64)");
    jdbc.execute("alter table assist_inbox add column if not exists receipt_token varchar(64)");
    backfillCommitments();
  }

  /** Existing inbox rows get the same deadline and a receipt of their own. */
  private void backfillCommitments() {
    jdbc.update(
        "update assist_inbox set due_at = created_at + ? where due_at = 0", InboxStore.DEADLINE_MS);
    List<String> missing =
        jdbc.query(
            "select request_id from assist_inbox where receipt_token is null or receipt_token = ''",
            (rs, row) -> rs.getString(1));
    SecureRandom random = new SecureRandom();
    for (String requestId : missing) {
      byte[] bytes = new byte[16];
      random.nextBytes(bytes);
      String receipt = HexFormat.of().formatHex(bytes);
      jdbc.update(
          "update assist_inbox set receipt_token = ?, receipt_hash = ? where request_id = ?",
          receipt,
          InboxStore.hash(receipt),
          requestId);
    }
  }

  private void ensureInboxTable() {
    jdbc.execute(
        """
        create table if not exists assist_inbox (
          request_id varchar(32) primary key,
          location_slug varchar(40) not null,
          placement_id varchar(16) not null,
          kind varchar(16) not null,
          assignee varchar(200),
          acknowledged boolean not null default false,
          notify_state varchar(16) not null,
          notify_attempts int not null default 0,
          created_at bigint not null
        )
        """);
  }

  private void ensureRecovery() {
    ensureRecoveryTables();
    jdbc.update("update accounts set email_verified = true where email_verified = false");
  }

  private void ensureRecoveryTables() {
    jdbc.execute("alter table accounts add column if not exists email_verified boolean default false not null");
    jdbc.execute(
        """
        create table if not exists account_tokens (
          id bigint generated by default as identity primary key,
          token_hash varchar(64) not null unique,
          account_id bigint not null,
          purpose varchar(16) not null,
          expires_at bigint not null,
          used_at bigint
        )
        """);
  }

  private void ensureInviteTables() {
    jdbc.execute("alter table accounts add column if not exists session_version int default 0 not null");
    jdbc.execute(
        """
        create table if not exists invitations (
          id bigint generated by default as identity primary key,
          token_hash varchar(64) not null unique,
          email varchar(200) not null,
          location_slug varchar(40) not null,
          role varchar(16) not null,
          expires_at bigint not null,
          used_at bigint,
          created_by bigint not null,
          created_at bigint not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists audit_events (
          id bigint generated by default as identity primary key,
          at bigint not null,
          actor_email varchar(200) not null,
          action varchar(40) not null,
          location_slug varchar(40),
          detail varchar(240) not null
        )
        """);
  }

  private void ensureMembershipTables() {
    jdbc.execute(
        """
        create table if not exists organizations (
          id bigint generated by default as identity primary key,
          slug varchar(40) not null unique,
          name varchar(120) not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists locations (
          id bigint generated by default as identity primary key,
          organization_id bigint not null,
          slug varchar(40) not null unique,
          name varchar(120) not null
        )
        """);
    jdbc.execute(
        """
        create table if not exists memberships (
          id bigint generated by default as identity primary key,
          account_id bigint not null,
          organization_id bigint not null,
          location_id bigint not null,
          role varchar(16) not null,
          unique (account_id, location_id)
        )
        """);
  }

  /** Each legacy owner keeps the same slug as one organization and one location. */
  private void backfillLegacyOwners() {
    List<long[]> owners =
        jdbc.query(
            """
            select id from accounts
            where role = 'owner' and company_slug is not null and company_slug <> ''
            """,
            (rs, row) -> new long[] {rs.getLong(1)});
    MembershipRepository memberships = new MembershipRepository(jdbc);
    for (long[] owner : owners) {
      jdbc.query(
          "select company_slug, company_name from accounts where id = ?",
          rs -> {
            if (rs.next()) memberships.attachOwner(owner[0], rs.getString(1), rs.getString(2));
            return null;
          },
          owner[0]);
    }
  }

  private void ensureAccountsTable() {
    jdbc.execute(
        """
        create table if not exists accounts (
          id bigint generated by default as identity primary key,
          email varchar(200) not null unique,
          password_hash varchar(100) not null,
          role varchar(16) not null,
          company_slug varchar(40),
          company_name varchar(120),
          created_at bigint not null
        )
        """);
  }

  private void ensureCreateRequestsTable() {
    jdbc.execute(
        """
        create table if not exists create_requests (
          request_key varchar(64) primary key,
          email varchar(200) not null,
          slug varchar(40),
          company_name varchar(120),
          password_hash varchar(100),
          password_reveal varchar(64),
          warning varchar(400),
          status varchar(16) not null,
          created_at bigint not null
        )
        """);
  }

  private void ensureMetaTable() {
    jdbc.execute(
        """
        create table if not exists schema_meta (
          singleton int primary key,
          version int not null,
          constraint schema_meta_singleton check (singleton = 1)
        )
        """);
  }

  private Integer readVersion() {
    if (!tableExists("SCHEMA_META")) {
      return null;
    }
    return jdbc.query(
        "select version from schema_meta where singleton = 1",
        rs -> rs.next() ? rs.getInt(1) : null);
  }

  private void writeVersion(int version) {
    Integer existing =
        jdbc.query(
            "select version from schema_meta where singleton = 1",
            rs -> rs.next() ? rs.getInt(1) : null);
    if (existing == null) {
      jdbc.update("insert into schema_meta (singleton, version) values (1, ?)", version);
    } else {
      jdbc.update("update schema_meta set version = ? where singleton = 1", version);
    }
  }

  private boolean tableExists(String name) {
    Integer count =
        jdbc.queryForObject(
            """
            select count(*) from information_schema.tables
            where upper(table_name) = ? and upper(table_schema) = 'PUBLIC'
            """,
            Integer.class,
            name);
    return count != null && count > 0;
  }
}
