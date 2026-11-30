package com.ejr.managekitchen.customer.reservation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TableReservationRepository extends JpaRepository<TableReservation, Long> {

    List<TableReservation> findByClientIdOrderByReservationDateDescTimeSlotDesc(Long clientId);

    Optional<TableReservation> findByIdAndClientId(Long id, Long clientId);

    List<TableReservation> findByReservationDateAndStatus(LocalDate reservationDate, ReservationStatus status);

    List<TableReservation> findByReservationDateAndStatusIn(LocalDate reservationDate,
                                                            Collection<ReservationStatus> statuses);

    List<TableReservation> findByReservationDateAndTimeSlotAndStatusIn(LocalDate reservationDate,
                                                                       String timeSlot,
                                                                       Collection<ReservationStatus> statuses);

    List<TableReservation> findByReservationDateOrderByTimeSlotAscCreatedAtAsc(LocalDate reservationDate);

    boolean existsByReservationDateAndTimeSlotAndTableCodeAndStatusIn(LocalDate reservationDate,
                                                                      String timeSlot,
                                                                      String tableCode,
                                                                      Collection<ReservationStatus> statuses);

    @Query("""
            SELECT COALESCE(SUM(r.guestsCount), 0)
            FROM TableReservation r
            WHERE r.reservationDate = :date
              AND r.timeSlot = :timeSlot
              AND r.status IN :statuses
            """)
    int sumGuestsByDateAndTimeSlotAndStatusIn(@Param("date") LocalDate date,
                                              @Param("timeSlot") String timeSlot,
                                              @Param("statuses") Collection<ReservationStatus> statuses);
}