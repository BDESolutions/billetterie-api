package fr.ynov.billetterie.depot;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import fr.ynov.billetterie.domaine.JournalAction;

public interface JournalActionDepot extends MongoRepository<JournalAction, String> {

    List<JournalAction> findByEvenementIdOrderByHorodatageDesc(String evenementId, Pageable pagination);
}
