package tn.esprit.pi5eme.service.copytrading;

import tn.esprit.pi5eme.dto.copytrading.MasterEarningsResponse;
import tn.esprit.pi5eme.dto.copytrading.MasterProfileResponse;
import tn.esprit.pi5eme.dto.copytrading.UpdateMasterProfileRequest;

public interface ICopyMasterService {

    MasterProfileResponse profile(Long userId);

    MasterProfileResponse update(Long userId, UpdateMasterProfileRequest request);

    MasterEarningsResponse earnings(Long userId);
}
