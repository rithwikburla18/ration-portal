package com.rationportal.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rationportal.model.RationCardApplication;
import com.rationportal.repository.RationCardApplicationRepository;
import com.rationportal.service.NotificationService;
import com.rationportal.service.RationCardIssuanceService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping({
        "/api/applications/ration-card",
        "/api/applications"
})
public class RationCardApplicationController {

    private final RationCardApplicationRepository repository;
    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;
    private final RationCardIssuanceService rationCardIssuanceService;

    private static final Set<String> CARD_TYPES = Set.of("PHH", "AAY", "NPHH", "BPL", "APL");

    private static final Set<String> ALLOWED_STATUSES = Set.of(
            "SUBMITTED",
            "PENDING",
            "VERIFIED",
            "APPROVED",
            "REJECTED"
    );

    public RationCardApplicationController(
            RationCardApplicationRepository repository,
            ObjectMapper objectMapper,
            NotificationService notificationService,
            RationCardIssuanceService rationCardIssuanceService) {

        this.repository = repository;
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
        this.rationCardIssuanceService = rationCardIssuanceService;
    }

    @PostMapping
    public ResponseEntity<?> submitApplication(
            @RequestBody @NonNull Map<String, Object> request,
            Authentication authentication) {

        if (!isAuthenticated(authentication)) {
            return ResponseEntity.status(401)
                    .body(Map.of(
                            "message",
                            "Authentication required."
                    ));
        }

        try {
            String headOfFamily = getString(request, "headOfFamily");
            String mobile = getString(request, "mobile");
            String email = authentication.getName();
            String cardType = getString(request, "cardType").toUpperCase(Locale.ROOT);
            String address = getString(request, "address");
            String district = getString(request, "district");
            String state = getString(request, "state");
            String pincode = getString(request, "pincode");

            Object familyMembersObject = request.get("familyMembers");

            if (headOfFamily.isBlank()
                    || mobile.isBlank()
                    || email.isBlank()
                    || address.isBlank()
                    || district.isBlank()
                    || state.isBlank()
                    || pincode.isBlank()
                    || familyMembersObject == null) {

                return ResponseEntity.badRequest()
                        .body(Map.of(
                                "message",
                                "All required application details must be provided."
                        ));
            }

            if (!cardType.isEmpty() && !CARD_TYPES.contains(cardType)) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "Choose a supported ration card type or leave it as Not sure yet."));
            }
            if (headOfFamily.length() > 120
                    || address.length() > 2000 || district.length() > 100
                    || state.length() > 100) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "One or more application fields exceed the allowed length."));
            }
            if (!mobile.matches("^(?:\\+91)?[6-9][0-9]{9}$")) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "Enter a valid Indian mobile number."));
            }
            if (!pincode.matches("^[0-9]{6}$")) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "Pincode must contain exactly six digits."));
            }

            if (!(familyMembersObject instanceof List<?> familyMembers)) {

                return ResponseEntity.badRequest()
                        .body(Map.of(
                                "message",
                                "Family members data must be a valid list."
                        ));
            }

            if (familyMembers.isEmpty()) {

                return ResponseEntity.badRequest()
                        .body(Map.of(
                                "message",
                                "At least one family member is required."
                        ));
            }

            if (familyMembers.size() > 50) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "A maximum of 50 family members can be submitted per application."));
            }
            for (int index = 0; index < familyMembers.size(); index++) {
                Object item = familyMembers.get(index);
                if (!(item instanceof Map<?, ?> member)) {
                    return ResponseEntity.badRequest().body(Map.of(
                            "message", "Family member row " + (index + 1) + " must be an object."));
                }
                String name = member.get("name") == null ? "" : member.get("name").toString().trim();
                String ageText = member.get("age") == null ? "" : member.get("age").toString().trim();
                String gender = member.get("gender") == null ? "" : member.get("gender").toString().trim();
                String relationship = member.get("relationship") == null ? "" : member.get("relationship").toString().trim();
                int age;
                try {
                    age = Integer.parseInt(ageText);
                } catch (NumberFormatException exception) {
                    return ResponseEntity.badRequest().body(Map.of(
                            "message", "Family member row " + (index + 1) + " must contain a valid whole-number age."));
                }
                if (name.isBlank() || name.length() > 120 || age < 0 || age > 120
                        || gender.isBlank() || gender.length() > 20
                        || relationship.isBlank() || relationship.length() > 60) {
                    return ResponseEntity.badRequest().body(Map.of(
                            "message", "Family member row " + (index + 1) + " contains invalid or incomplete details."));
                }
            }

            RationCardApplication application =
                    new RationCardApplication();

            application.setApplicationNumber(
                    "RCAPP-" + UUID.randomUUID()
                            .toString()
                            .replace("-", "")
                            .substring(0, 12)
                            .toUpperCase()
            );

            application.setApplicantName(headOfFamily);
            application.setMobile(mobile);
            application.setEmail(email);
            application.setCardType(cardType.isEmpty() ? null : cardType);
            application.setFamilyMembers(familyMembers.size());

            application.setFamilyMembersData(
                    objectMapper.writeValueAsString(familyMembers)
            );

            application.setAddress(address);
            application.setDistrict(district);
            application.setState(state);
            application.setPincode(pincode);
            application.setStatus("SUBMITTED");

            RationCardApplication savedApplication =
                    repository.save(application);

            try {
                notificationService.sendApplicationSubmittedEmail(
                        savedApplication.getEmail(),
                        savedApplication.getApplicantName(),
                        savedApplication.getApplicationNumber()
                );
            } catch (Exception notificationException) {
                System.err.println(
                        "APPLICATION SUBMITTED EMAIL NOTIFICATION FAILED: "
                                + notificationException.getMessage()
                );
            }

            try {
                notificationService.sendApplicationSubmittedSms(
                        savedApplication.getMobile(),
                        savedApplication.getApplicationNumber()
                );
            } catch (Exception notificationException) {
                System.err.println(
                        "APPLICATION SUBMITTED SMS NOTIFICATION FAILED: "
                                + notificationException.getMessage()
                );
            }

            return ResponseEntity.ok(savedApplication);

        } catch (JsonProcessingException e) {

            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "message",
                            "Unable to process family member information."
                    ));

        } catch (Exception e) {

            return ResponseEntity.internalServerError()
                    .body(Map.of(
                            "message",
                            "Unable to submit the ration card application."
                    ));
        }
    }

    @GetMapping
    public ResponseEntity<?> getApplications(
            Authentication authentication) {

        if (!isAuthenticated(authentication)) {
            return ResponseEntity.status(401)
                    .body(Map.of(
                            "message",
                            "Authentication required."
                    ));
        }

        boolean isAdmin = isAdmin(authentication);

        List<RationCardApplication> applications;

        if (isAdmin) {
            applications = repository.findAll();
        } else {
            applications =
                    repository.findAllByEmailOrderByCreatedAtDesc(
                            authentication.getName()
                    );
        }

        return ResponseEntity.ok(applications);
    }

    @GetMapping("/{applicationNumber}")
    public ResponseEntity<?> getApplicationByNumber(
            @PathVariable @NonNull String applicationNumber,
            Authentication authentication) {

        if (!isAuthenticated(authentication)) {
            return ResponseEntity.status(401)
                    .body(Map.of(
                            "message",
                            "Authentication required."
                    ));
        }

        RationCardApplication application =
                repository.findByApplicationNumber(applicationNumber)
                        .orElse(null);

        if (application == null) {
            return ResponseEntity.status(404)
                    .body(Map.of(
                            "message",
                            "Application not found."
                    ));
        }

        boolean isAdmin = isAdmin(authentication);

        if (!isAdmin
                && !authentication.getName()
                .equalsIgnoreCase(application.getEmail())) {

            return ResponseEntity.status(404)
                    .body(Map.of(
                            "message",
                            "Application not found."
                    ));
        }

        return ResponseEntity.ok(application);
    }

    @PutMapping("/{applicationNumber}/status")
    @Transactional
    public ResponseEntity<?> updateApplicationStatus(
            @PathVariable @NonNull String applicationNumber,
            @RequestBody @NonNull Map<String, Object> request,
            Authentication authentication) {

        if (!isAuthenticated(authentication)) {
            return ResponseEntity.status(401)
                    .body(Map.of(
                            "message",
                            "Authentication required."
                    ));
        }

        if (!isAdmin(authentication)) {

            return ResponseEntity.status(403)
                    .body(Map.of(
                            "message",
                            "Only administrators can update application status."
                    ));
        }

        String requestedStatus = getString(request, "status");

        if (requestedStatus.isBlank()) {

            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "message",
                            "Application status is required."
                    ));
        }

        String normalizedStatus =
                requestedStatus.toUpperCase(Locale.ROOT);

        if (!ALLOWED_STATUSES.contains(normalizedStatus)) {

            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "message",
                            "Invalid application status.",
                            "allowedStatuses",
                            ALLOWED_STATUSES
                    ));
        }

        RationCardApplication application =
                repository.findForReview(applicationNumber)
                        .orElse(null);

        if (application == null) {

            return ResponseEntity.status(404)
                    .body(Map.of(
                            "message",
                            "Application not found."
                    ));
        }

        String previousStatus = application.getStatus();
        if (!isAllowedTransition(previousStatus, normalizedStatus)) {
            return ResponseEntity.status(409).body(Map.of(
                    "message", "Application status cannot be changed from "
                            + (previousStatus == null ? "UNKNOWN" : previousStatus)
                            + " to " + normalizedStatus + ".",
                    "previousStatus", previousStatus == null ? "" : previousStatus,
                    "requestedStatus", normalizedStatus));
        }
        String assignedType = getString(request, "cardType").toUpperCase(Locale.ROOT);
        if (!assignedType.isEmpty()) {
            if (!CARD_TYPES.contains(assignedType)) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "Choose a supported ration card type."));
            }
            if ("APPROVED".equalsIgnoreCase(previousStatus) || "REJECTED".equalsIgnoreCase(previousStatus)) {
                return ResponseEntity.status(409).body(Map.of(
                        "message", "The card type cannot be changed after a final decision."));
            }
        }
        String reviewedType = assignedType.isEmpty() ? application.getCardType() : assignedType;
        if ("APPROVED".equals(normalizedStatus) && (reviewedType == null || reviewedType.isBlank())) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "Assign a ration card type before approving this application."));
        }

        application.setCardType(reviewedType);
        application.setStatus(normalizedStatus);
        if ("REJECTED".equals(normalizedStatus)) {
            String reason = getString(request, "rejectionReason");
            if (reason.isBlank()) reason = getString(request, "reason");
            application.setRejectionReason(reason.isBlank() ? "Your application did not meet the verification requirements." : reason);
            application.setCompletionStatus("NOT_APPLICABLE");
        } else if ("APPROVED".equals(normalizedStatus)) {
            application.setRejectionReason(null);
        }
        RationCardApplication savedApplication = repository.save(application);
        rationCardIssuanceService.processApplicationStatus(savedApplication);
        savedApplication = repository.save(savedApplication);

        try {
            notificationService.sendApplicationStatusEmail(
                    savedApplication.getEmail(),
                    savedApplication.getApplicantName(),
                    savedApplication.getApplicationNumber(),
                    savedApplication.getStatus()
            );
        } catch (Exception notificationException) {
            System.err.println(
                    "APPLICATION STATUS EMAIL NOTIFICATION FAILED: "
                            + notificationException.getMessage()
            );
        }

        try {
            notificationService.sendApplicationStatusSms(
                    savedApplication.getMobile(),
                    savedApplication.getApplicationNumber(),
                    savedApplication.getStatus()
            );
        } catch (Exception notificationException) {
            System.err.println(
                    "APPLICATION STATUS SMS NOTIFICATION FAILED: "
                            + notificationException.getMessage()
            );
        }

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "Application status updated successfully.",
                        "applicationNumber",
                        savedApplication.getApplicationNumber(),
                        "previousStatus",
                        previousStatus == null ? "" : previousStatus,
                        "status",
                        savedApplication.getStatus(),
                        "emailNotification",
                        "ATTEMPTED",
                        "smsNotification",
                        "ATTEMPTED",
                        "application",
                        savedApplication
                )
        );
    }

    private boolean isAllowedTransition(String currentStatus, String nextStatus) {
        String current = currentStatus == null ? "" : currentStatus.trim().toUpperCase(java.util.Locale.ROOT);
        String next = nextStatus == null ? "" : nextStatus.trim().toUpperCase(java.util.Locale.ROOT);
        if (current.equals(next)) return true;
        return switch (current) {
            case "SUBMITTED" -> Set.of("PENDING", "VERIFIED", "APPROVED", "REJECTED").contains(next);
            case "PENDING" -> Set.of("VERIFIED", "APPROVED", "REJECTED").contains(next);
            case "VERIFIED" -> Set.of("APPROVED", "REJECTED").contains(next);
            default -> false;
        };
    }

    private boolean isAuthenticated(Authentication authentication) {

        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getName() != null
                && !authentication.getName().isBlank();
    }

    private boolean isAdmin(Authentication authentication) {

        if (!isAuthenticated(authentication)) {
            return false;
        }

        for (var authority : authentication.getAuthorities()) {
            if ("ROLE_ADMIN".equals(authority.getAuthority())) return true;
        }
        return false;
    }

    private String getString(
            Map<String, Object> request,
            String fieldName) {

        Object value = request.get(fieldName);

        if (value == null) {
            return "";
        }

        return value.toString().trim();
    }
}
