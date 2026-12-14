package com.knowledgepath.api.pet;

import com.knowledgepath.api.user.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PetAssetRepository extends JpaRepository<PetAsset, String> {
  Optional<PetAsset> findByIdAndUser(String id, User user);

  List<PetAsset> findAllByUserOrderByCreatedAtDesc(User user);
}
