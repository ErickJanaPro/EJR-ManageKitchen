package com.ejr.managekitchen.supplychain.recipe;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DishRepository extends JpaRepository<Dish, Long> {

    @Query("select distinct d from Dish d left join fetch d.lines l left join fetch l.ingredient order by d.name")
    List<Dish> findAllWithLines();

    @Query("select distinct d from Dish d left join fetch d.lines l left join fetch l.ingredient where d.id = :id")
    Optional<Dish> findWithLinesById(Long id);

    @Query("select distinct d from Dish d left join fetch d.lines l left join fetch l.ingredient where d.id in :ids")
    List<Dish> findAllWithLinesByIdIn(Collection<Long> ids);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
