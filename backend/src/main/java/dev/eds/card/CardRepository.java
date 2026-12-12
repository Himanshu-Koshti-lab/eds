package dev.eds.card;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CardRepository extends JpaRepository<Card, Long> {

	Optional<Card> findByPanHash(String panHash);

	boolean existsByPanHash(String panHash);

	long countByStatus(CardStatus status);

	@Query("select c from Card c order by c.id")
	List<Card> listAll();
}
