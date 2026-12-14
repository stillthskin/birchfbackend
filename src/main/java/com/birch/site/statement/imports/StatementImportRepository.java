package com.birch.site.statement.imports;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StatementImportRepository extends JpaRepository<StatementImport, Long> {
    List<StatementImport> findByFileSha256OrderByUploadedAtDesc(String fileSha256);

    List<StatementImport> findTop20ByOrderByUploadedAtDesc();
}
