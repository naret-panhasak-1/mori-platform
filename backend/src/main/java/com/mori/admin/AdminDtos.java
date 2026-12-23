package com.mori.admin;

import com.mori.catalog.OptionGroupType;
import com.mori.loyalty.BalanceType;
import com.mori.loyalty.LoyaltyDtos.LoyaltySummary;
import com.mori.membership.CardStatus;
import com.mori.membership.CardTxType;
import com.mori.membership.MembershipDtos.CardDto;
import com.mori.notification.NotificationCategory;
import com.mori.order.OrderDtos.OrderResponse;
import com.mori.order.OrderDtos.OrderSummary;
import com.mori.order.OrderStatus;
import com.mori.order.OrderType;
import com.mori.outlet.OutletStatus;
import com.mori.payment.PaymentDtos.PaymentResponse;
import com.mori.promotion.PromotionType;
import com.mori.reward.RewardType;
import com.mori.user.UserRole;
import com.mori.user.UserStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AdminDtos {

    private AdminDtos() {
    }

    // ---------- catalog ----------
    public record CategoryRequest(@NotBlank @Size(max = 100) String name, int sortOrder, Boolean active) {
    }

    public record CategoryDto(UUID id, String name, int sortOrder, boolean active) {
    }

    public record ProductRequest(
            @NotNull UUID categoryId,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 2000) String description,
            @Size(max = 500) String imageUrl,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal basePrice,
            boolean featured,
            int sortOrder,
            Boolean active,
            List<UUID> optionGroupIds) {
    }

    public record ProductDto(UUID id, UUID categoryId, String name, String description, String imageUrl,
                             BigDecimal basePrice, boolean active, boolean featured, int sortOrder,
                             List<UUID> optionGroupIds) {
    }

    public record AvailabilityRequest(@NotNull UUID outletId, boolean available) {
    }

    public record OptionGroupRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull OptionGroupType type,
            @Min(0) int minSelect,
            @Min(1) int maxSelect) {
    }

    public record OptionRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull @Digits(integer = 10, fraction = 2) BigDecimal priceDelta,
            int sortOrder,
            Boolean active) {
    }

    public record OptionAdminDto(UUID id, UUID groupId, String name, BigDecimal priceDelta, int sortOrder,
                                 boolean active) {
    }

    public record OptionGroupDto(UUID id, String name, OptionGroupType type, int minSelect, int maxSelect,
                                 List<OptionAdminDto> options) {
    }

    // ---------- outlets ----------
    public record OutletRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 500) String address,
            @Size(max = 100) String city,
            @Size(max = 100) String district,
            @NotNull @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 6) BigDecimal latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal longitude,
            @Size(max = 32) String phone,
            Map<String, Object> openingHours,
            @NotNull OutletStatus status,
            boolean pickupEnabled,
            boolean selfOrderEnabled,
            @Min(1) @Max(240) int prepMinutes) {
    }

    public record AdminOutletDto(UUID id, String name, String address, String city, String district,
                                 BigDecimal latitude, BigDecimal longitude, String phone,
                                 Map<String, Object> openingHours, OutletStatus status, boolean pickupEnabled,
                                 boolean selfOrderEnabled, int prepMinutes) {
    }

    public record TableCreateRequest(@NotBlank @Size(max = 50) String label) {
    }

    public record TableUpdateRequest(boolean active) {
    }

    public record TableAdminDto(UUID id, UUID outletId, String label, String qrToken, boolean active) {
    }

    public record StaffDto(UUID userId, String fullName, String email, String role) {
    }

    // ---------- promotions, rewards, banners, loyalty rules ----------
    public record PromotionRequest(
            @NotBlank @Size(max = 150) String title,
            @Size(max = 2000) String description,
            @Size(max = 500) String bannerUrl,
            @NotNull PromotionType type,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal value,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal minOrder,
            boolean memberOnly,
            @Min(1) Integer usageLimit,
            @NotNull Instant startsAt,
            @NotNull Instant endsAt,
            boolean active,
            List<UUID> productIds,
            List<UUID> outletIds) {
    }

    public record AdminPromotionDto(UUID id, String title, String description, String bannerUrl, PromotionType type,
                                    BigDecimal value, BigDecimal minOrder, boolean memberOnly, Integer usageLimit,
                                    Instant startsAt, Instant endsAt, boolean active, List<UUID> productIds,
                                    List<UUID> outletIds, long usageCount) {
    }

    public record RewardRequest(
            @NotBlank @Size(max = 150) String name,
            @Size(max = 500) String description,
            @Min(1) int costBubbles,
            @NotNull RewardType type,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal value,
            @Min(1) @Max(365) int validityDays,
            Boolean active) {
    }

    public record AdminRewardDto(UUID id, String name, String description, int costBubbles, RewardType type,
                                 BigDecimal value, int validityDays, boolean active) {
    }

    public record BannerRequest(
            @NotBlank @Size(max = 150) String title,
            @Size(max = 500) String text,
            @NotBlank @Size(max = 500) String imageUrl,
            @Size(max = 255) String destination,
            int sortOrder,
            boolean active,
            Instant startsAt,
            Instant endsAt) {
    }

    public record BannerAdminDto(UUID id, String title, String text, String imageUrl, String destination,
                                 int sortOrder, boolean active, Instant startsAt, Instant endsAt) {
    }

    public record LoyaltyRulesRequest(
            @Min(0) int pointsPerUnit,
            @Min(0) int bubblesPerUnit,
            @Min(1) int redeemPointsPerUnit,
            @Min(1) Integer pointsExpiryDays) {
    }

    public record LoyaltyRulesDto(int pointsPerUnit, int bubblesPerUnit, int redeemPointsPerUnit,
                                  Integer pointsExpiryDays) {
    }

    // ---------- customers ----------
    public record CustomerListItem(UUID id, String phone, String fullName, String email, UserStatus status,
                                   Instant createdAt) {
    }

    public record CustomerDetail(UUID id, String phone, String fullName, String email, LocalDate dateOfBirth,
                                 String gender, String preferredLanguage, UserStatus status, Instant createdAt,
                                 Instant lastLoginAt, LoyaltySummary loyalty, List<CardDto> cards,
                                 List<OrderSummary> recentOrders) {
    }

    public record CustomerStatusRequest(
            @NotNull UserStatus status,
            @NotBlank @Size(min = 5, max = 255) String reason) {
    }

    public record LoyaltyAdjustmentRequest(
            @NotNull BalanceType balanceType,
            int amount,
            @NotBlank @Size(min = 5, max = 255) String reason) {
    }

    // ---------- cards ----------
    public record IssueCardRequest(
            @NotBlank @Pattern(regexp = "[0-9]{12,19}", message = "must be 12 to 19 digits") String cardNumber,
            @NotBlank @Pattern(regexp = "\\d{4,6}", message = "must be 4 to 6 digits") String pin,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal initialBalance) {
    }

    public record AdminCardDto(UUID id, String last4, CardStatus status, BigDecimal balance, UUID userId,
                               Instant linkedAt, Instant createdAt) {
    }

    public record CardStatusRequest(@NotNull CardStatus status) {
    }

    public record CardAdjustRequest(
            @NotNull CardTxType type,
            @NotNull @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @Size(max = 255) String note) {
    }

    // ---------- orders and payments ----------
    public record AdminOrderRow(UUID id, String orderNumber, UUID userId, String customerName, String customerPhone,
                                UUID outletId, String outletName, OrderType type, OrderStatus status,
                                BigDecimal total, String currency, Instant createdAt, Instant paidAt) {
    }

    public record AdminOrderDetail(OrderResponse order, String customerName, String customerPhone,
                                   List<PaymentResponse> payments) {
    }

    public record AdminStatusRequest(@NotNull OrderStatus status) {
    }

    public record RefundRequest(@NotBlank @Size(min = 5, max = 255) String reason) {
    }

    // ---------- dashboard ----------
    public record DayPoint(LocalDate day, BigDecimal sales, long orders) {
    }

    public record NamedAmount(String name, long quantity, BigDecimal amount) {
    }

    public record LoyaltyActivity(long pointsIssued, long pointsRedeemed, long bubblesIssued, long bubblesRedeemed) {
    }

    public record DashboardResponse(int days, BigDecimal totalSales, long paidOrders, long activeOrders,
                                    long cancelledOrders, long totalCustomers, long newCustomers,
                                    Map<String, Long> ordersByStatus, List<DayPoint> salesByDay,
                                    List<NamedAmount> salesByOutlet, List<NamedAmount> topProducts,
                                    LoyaltyActivity loyalty) {
    }

    // ---------- campaigns ----------
    public record CampaignRequest(
            @NotBlank @Size(max = 150) String title,
            @NotBlank @Size(max = 1000) String body,
            @NotNull NotificationCategory category,
            @Size(max = 255) String deepLink,
            @NotNull CampaignAudience audience,
            UUID segmentId,
            Instant scheduledAt) {
    }

    public record CampaignDto(UUID id, String title, String body, NotificationCategory category, String deepLink,
                              CampaignAudience audience, UUID segmentId, Instant scheduledAt, CampaignStatus status,
                              Instant sentAt, Integer recipientCount, Instant createdAt) {

        public static CampaignDto from(NotificationCampaign c) {
            return new CampaignDto(c.getId(), c.getTitle(), c.getBody(), c.getCategory(), c.getDeepLink(),
                    c.getAudience(), c.getSegmentId(), c.getScheduledAt(), c.getStatus(), c.getSentAt(),
                    c.getRecipientCount(), c.getCreatedAt());
        }
    }

    // ---------- back-office users ----------
    public record CreateStaffRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 10, max = 100) String password,
            @NotBlank @Size(max = 100) String fullName,
            @NotNull UserRole role,
            List<String> permissions) {

        public CreateStaffRequest(String email, String password, String fullName, UserRole role) {
            this(email, password, fullName, role, null);
        }
    }

    /** permissions: null leaves them unchanged; an empty list resets to the role defaults. */
    public record UpdateStaffRequest(@Size(max = 100) String fullName, UserRole role, List<String> permissions) {

        public UpdateStaffRequest(String fullName, UserRole role) {
            this(fullName, role, null);
        }
    }

    public record StaffStatusRequest(@NotNull UserStatus status) {
    }

    public record ResetPasswordRequest(@NotBlank @Size(min = 10, max = 100) String newPassword) {
    }

    /** permissions: what the user can do now; customPermissions: true when set explicitly instead of by role. */
    public record AdminUserDto(UUID id, String email, String fullName, UserRole role, UserStatus status,
                               Instant lastLoginAt, Instant createdAt, List<String> permissions,
                               boolean customPermissions) {
    }
}
