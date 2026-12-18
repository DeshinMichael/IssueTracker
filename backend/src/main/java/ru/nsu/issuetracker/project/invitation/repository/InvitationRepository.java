package ru.nsu.issuetracker.project.invitation.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.invitation.entity.DeliveryStatus;
import ru.nsu.issuetracker.project.invitation.entity.Invitation;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {
    Optional<Invitation> findByTokenHash(String tokenHash);

    @Query(value = """
            select p.id from projects p join project_invitations i on i.project_id = p.id
            where i.id = :id or i.token_hash = :hash for update of p
            """, nativeQuery = true)
    Optional<UUID> lockProject(UUID id, String hash);

    List<Invitation> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    @Query("""
            select i from Invitation i where i.inviteeId = :userId and i.email = :email
            and i.status = PENDING and i.expiresAt > :now order by i.createdAt desc
            """)
    List<Invitation> incoming(UUID userId, String email, Instant now);

    @Modifying
    @Query("""
            update Invitation i set i.status = EXPIRED
            where i.project.id = :projectId and i.status = PENDING and i.expiresAt <= :now
            """)
    void expire(UUID projectId, Instant now);

    @Query("""
            select count(i) > 0 from Invitation i
            where i.project.id = :projectId and i.email = :email and i.status = PENDING
            """)
    boolean hasPending(UUID projectId, String email);

    @Query("""
            select count(i) > 0 from Invitation i
            where i.project.id = :projectId and i.roleId = :roleId and i.status = PENDING
            """)
    boolean hasPendingRole(UUID projectId, UUID roleId);

    @Transactional
    @Modifying
    @Query("update Invitation i set i.deliveryStatus = :status where i.id = :id and i.tokenHash = :hash")
    void finishDelivery(UUID id, String hash, DeliveryStatus status);
}
