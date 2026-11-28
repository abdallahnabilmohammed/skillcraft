package com.skillcraft.xp;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface XpLedgerEntryRepository extends JpaRepository<XpLedgerEntry, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    List<XpLedgerEntry> findByStudentIdOrderByCreatedAtDesc(Long studentId);
}
