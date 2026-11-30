package com.ejr.managekitchen.customer.reservation;

import com.ejr.managekitchen.common.exception.ConflictException;
import com.ejr.managekitchen.common.exception.NotFoundException;
import com.ejr.managekitchen.common.security.AuthenticatedUser;
import com.ejr.managekitchen.common.security.Role;
import com.ejr.managekitchen.customer.reservation.dto.CreateReservationRequest;
import com.ejr.managekitchen.customer.reservation.dto.ReservationResponse;
import com.ejr.managekitchen.customer.reservation.dto.SlotAvailabilityResponse;
import com.ejr.managekitchen.customer.reservation.dto.TableSlotDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestion des réservations de table, du plan de salle (11 tables / 40 places) et du suivi en salle.
 */
@Service
@Transactional
public class ReservationService {

    public static final int MAX_CAPACITY_PER_SLOT = 40;
    public static final List<String> LUNCH_SLOTS = List.of("12:00", "12:45", "13:30");
    public static final List<String> DINNER_SLOTS = List.of("19:30", "20:30", "21:30");
    public static final List<String> ALLOWED_SLOTS = List.of("12:00", "12:45", "13:30", "19:30", "20:30", "21:30");

    private static final List<ReservationStatus> ACTIVE_STATUSES =
            List.of(ReservationStatus.CONFIRMEE, ReservationStatus.INSTALLEE);
    private static final ZoneId PARIS_ZONE = ZoneId.of("Europe/Paris");

    private final TableReservationRepository reservationRepository;

    public ReservationService(TableReservationRepository reservationRepository) {
        this.reservationRepository = reservationRepository;
    }

    @Transactional(readOnly = true)
    public List<SlotAvailabilityResponse> getAvailability(LocalDate date) {
        if (date == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date est obligatoire");
        }

        Map<String, List<TableReservation>> activeBySlot = reservationRepository
                .findByReservationDateAndStatusIn(date, ACTIVE_STATUSES)
                .stream()
                .collect(Collectors.groupingBy(TableReservation::getTimeSlot));

        LocalDate today = LocalDate.now(PARIS_ZONE);
        LocalTime now = LocalTime.now(PARIS_ZONE);

        return ALLOWED_SLOTS.stream().map(slot -> {
            List<TableReservation> slotReservations = activeBySlot.getOrDefault(slot, List.of());
            int reserved = slotReservations.stream().mapToInt(TableReservation::getGuestsCount).sum();
            int remaining = Math.max(0, MAX_CAPACITY_PER_SLOT - reserved);
            boolean past = isSlotInPast(date, slot, today, now);
            String service = LUNCH_SLOTS.contains(slot) ? "DEJEUNER" : "DINER";

            Map<String, ReservationStatus> statusByTable = new HashMap<>();
            for (TableReservation r : slotReservations) {
                if (r.getTableCode() != null) {
                    statusByTable.put(r.getTableCode(), r.getStatus());
                }
            }

            List<TableSlotDto> tables = Arrays.stream(DiningTable.values())
                    .map(table -> {
                        ReservationStatus st = statusByTable.get(table.code());
                        String state = st == ReservationStatus.INSTALLEE
                                ? "INSTALLEE"
                                : (st == ReservationStatus.CONFIRMEE ? "RESERVEE" : "LIBRE");
                        return new TableSlotDto(
                                table.code(),
                                table.label(),
                                table.zone(),
                                table.capacity(),
                                table.shape(),
                                state
                        );
                    })
                    .toList();

            return new SlotAvailabilityResponse(
                    slot,
                    service,
                    MAX_CAPACITY_PER_SLOT,
                    reserved,
                    remaining,
                    !past && remaining > 0,
                    tables
            );
        }).toList();
    }

    public ReservationResponse createReservation(AuthenticatedUser client, CreateReservationRequest request) {
        String slot = request.timeSlot().trim();
        if (!ALLOWED_SLOTS.contains(slot)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Créneau horaire invalide : " + slot + " (créneaux autorisés : " + String.join(", ", ALLOWED_SLOTS) + ")");
        }

        LocalDate today = LocalDate.now(PARIS_ZONE);
        LocalTime now = LocalTime.now(PARIS_ZONE);
        if (isSlotInPast(request.reservationDate(), slot, today, now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Impossible de réserver un créneau déjà passé");
        }

        int reserved = reservationRepository.sumGuestsByDateAndTimeSlotAndStatusIn(
                request.reservationDate(), slot, ACTIVE_STATUSES);
        int remaining = Math.max(0, MAX_CAPACITY_PER_SLOT - reserved);

        if (request.guestsCount() > remaining) {
            throw new ConflictException(
                    "Capacité insuffisante sur le créneau " + slot + " (" + remaining + " place(s) restante(s))");
        }

        String assignedCode;
        String assignedZone;

        if (request.tableCode() != null && !request.tableCode().isBlank()) {
            DiningTable table = DiningTable.findByCode(request.tableCode())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "Table inconnue : " + request.tableCode()));

            if (request.guestsCount() > table.capacity()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La " + table.label() + " accueille au maximum " + table.capacity() + " personnes");
            }

            boolean taken = reservationRepository.existsByReservationDateAndTimeSlotAndTableCodeAndStatusIn(
                    request.reservationDate(), slot, table.code(), ACTIVE_STATUSES);
            if (taken) {
                throw new ConflictException(
                        "La " + table.label() + " (" + table.code() + ") vient d'être réservée sur ce créneau");
            }
            assignedCode = table.code();
            assignedZone = table.zone();
        } else {
            Set<String> takenCodes = reservationRepository
                    .findByReservationDateAndTimeSlotAndStatusIn(request.reservationDate(), slot, ACTIVE_STATUSES)
                    .stream()
                    .map(TableReservation::getTableCode)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            DiningTable autoTable = Arrays.stream(DiningTable.values())
                    .filter(t -> !takenCodes.contains(t.code()))
                    .filter(t -> t.capacity() >= request.guestsCount())
                    .min(Comparator.comparingInt(DiningTable::capacity))
                    .orElse(null);

            if (autoTable != null) {
                assignedCode = autoTable.code();
                assignedZone = autoTable.zone();
            } else if (request.guestsCount() > 6) {
                assignedCode = "GROUPE";
                assignedZone = "Salle centrale";
            } else {
                throw new ConflictException(
                        "Aucune table individuelle libre ne peut accueillir " + request.guestsCount() + " personnes sur ce créneau");
            }
        }

        String clientName = (request.clientName() != null && !request.clientName().isBlank())
                ? request.clientName().trim()
                : "Client #" + client.id();
        String notes = (request.notes() != null && !request.notes().isBlank())
                ? request.notes().trim()
                : null;

        TableReservation saved = reservationRepository.save(new TableReservation(
                client.id(),
                clientName,
                request.reservationDate(),
                slot,
                request.guestsCount(),
                assignedCode,
                assignedZone,
                notes
        ));
        return ReservationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> findMyReservations(AuthenticatedUser client) {
        return reservationRepository
                .findByClientIdOrderByReservationDateDescTimeSlotDesc(client.id())
                .stream()
                .map(ReservationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> findForStaffByDate(LocalDate date) {
        LocalDate target = date != null ? date : LocalDate.now(PARIS_ZONE);
        return reservationRepository
                .findByReservationDateOrderByTimeSlotAscCreatedAtAsc(target)
                .stream()
                .map(ReservationResponse::from)
                .toList();
    }

    public ReservationResponse updateStatusForStaff(Long reservationId, ReservationStatus newStatus) {
        TableReservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new NotFoundException("Réservation introuvable : " + reservationId));

        if (reservation.getStatus() == ReservationStatus.ANNULEE && newStatus != ReservationStatus.ANNULEE) {
            throw new ConflictException("Impossible de modifier une réservation déjà annulée");
        }

        reservation.updateStatus(newStatus);
        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    public ReservationResponse cancelReservation(Long reservationId, AuthenticatedUser actor) {
        TableReservation reservation = (actor.hasRole(Role.CLIENT)
                ? reservationRepository.findByIdAndClientId(reservationId, actor.id())
                : reservationRepository.findById(reservationId))
                .orElseThrow(() -> new NotFoundException("Réservation introuvable : " + reservationId));

        if (reservation.getStatus() == ReservationStatus.ANNULEE) {
            throw new ConflictException("Cette réservation est déjà annulée");
        }
        if (actor.hasRole(Role.CLIENT) && reservation.getStatus() != ReservationStatus.CONFIRMEE) {
            throw new ConflictException("Cette réservation ne peut plus être annulée en ligne");
        }

        reservation.cancel();
        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    private static boolean isSlotInPast(LocalDate date, String slot, LocalDate today, LocalTime now) {
        if (date.isBefore(today)) {
            return true;
        }
        return date.isEqual(today) && !LocalTime.parse(slot).isAfter(now);
    }
}