package de.rci.files.internal;

import org.springframework.data.jpa.repository.JpaRepository;

interface StoredFileRepository extends JpaRepository<StoredFileEntity, String> {
}
