package ru.example.tickets.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.example.tickets.entity.ImportOperation;

public interface ImportOperationRepository extends JpaRepository<ImportOperation, Long> {
    Page<ImportOperation> findByUsername(String username, Pageable pageable);

    boolean existsByObjectKeyAndStatus(String objectKey, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select op from ImportOperation op where op.id = ?1")
    Optional<ImportOperation> findForUpdate(long id);

    @Modifying
    @Query(value = """
        with abandoned as (
            select id from import_operation
            where status = 'RUNNING' and object_key is not null and started_at < ?1
            order by started_at, id
            limit 100 for update skip locked
        )
        update import_operation op
        set status = 'FAILED', finished_at = localtimestamp,
            error = 'Импорт прерван. Загрузите файл повторно.'
        from abandoned where op.id = abandoned.id
        """, nativeQuery = true)
    int failAbandoned(LocalDateTime cutoff);
}
