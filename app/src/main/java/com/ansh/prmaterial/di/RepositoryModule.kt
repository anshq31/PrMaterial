package com.ansh.prmaterial.di

import com.ansh.prmaterial.data.firebase.FirebaseAuthRepository
import com.ansh.prmaterial.data.firebase.FirebaseGroupRepository
import com.ansh.prmaterial.data.firebase.FirebaseRequestRepository
import com.ansh.prmaterial.data.firebase.FirebaseInventoryRepository
import com.ansh.prmaterial.data.firebase.FirebaseAssetRepository
import com.ansh.prmaterial.data.export.XlsxExportRepository
import com.ansh.prmaterial.domain.repository.AuthRepository
import com.ansh.prmaterial.domain.repository.GroupRepository
import com.ansh.prmaterial.domain.repository.RequestRepository
import com.ansh.prmaterial.domain.repository.InventoryRepository
import com.ansh.prmaterial.domain.repository.AssetRepository
import com.ansh.prmaterial.domain.repository.ExportRepository
import com.ansh.prmaterial.domain.usecase.ExportRequestsToExcelUseCase
import com.ansh.prmaterial.domain.usecase.CreateDraftUseCase
import com.ansh.prmaterial.domain.usecase.CreateGroupUseCase
import com.ansh.prmaterial.domain.usecase.DeleteDraftUseCase
import com.ansh.prmaterial.domain.usecase.JoinGroupUseCase
import com.ansh.prmaterial.domain.usecase.DeleteGroupUseCase
import com.ansh.prmaterial.domain.usecase.RequestModificationsUseCase
import com.ansh.prmaterial.domain.usecase.SaveDraftUseCase
import com.ansh.prmaterial.domain.usecase.SignInUseCase
import com.ansh.prmaterial.domain.usecase.SignOutUseCase
import com.ansh.prmaterial.domain.usecase.SignUpUseCase
import com.ansh.prmaterial.domain.usecase.SubmitRequestUseCase
import com.ansh.prmaterial.domain.usecase.UpdateRequestStatusUseCase
import com.ansh.prmaterial.domain.usecase.ObserveGroupInventoryUseCase
import com.ansh.prmaterial.domain.usecase.AdjustInventoryQuantityUseCase
import com.ansh.prmaterial.domain.usecase.AddCustomInventoryItemUseCase
import com.ansh.prmaterial.domain.usecase.ObserveAssetSectionsUseCase
import com.ansh.prmaterial.domain.usecase.ObserveAssetLinesUseCase
import com.ansh.prmaterial.domain.usecase.ObserveLineMachinesUseCase
import com.ansh.prmaterial.domain.usecase.InitializeSharedAssetDirectoryUseCase
import com.ansh.prmaterial.domain.usecase.CreateAssetLineUseCase
import com.ansh.prmaterial.domain.usecase.SaveMachineAssetUseCase
import com.ansh.prmaterial.domain.usecase.DeleteMachineAssetUseCase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindings {
    @Binds @Singleton abstract fun auth(implementation: FirebaseAuthRepository): AuthRepository
    @Binds @Singleton abstract fun groups(implementation: FirebaseGroupRepository): GroupRepository
    @Binds @Singleton abstract fun requests(implementation: FirebaseRequestRepository): RequestRepository
    @Binds @Singleton abstract fun inventory(implementation: FirebaseInventoryRepository): InventoryRepository
    @Binds @Singleton abstract fun assets(implementation: FirebaseAssetRepository): AssetRepository
    @Binds @Singleton abstract fun exports(implementation: XlsxExportRepository): ExportRepository
}

@Module
@InstallIn(SingletonComponent::class)
object UseCaseProviders {
    @Provides fun signIn(repo: AuthRepository) = SignInUseCase(repo)
    @Provides fun signUp(repo: AuthRepository) = SignUpUseCase(repo)
    @Provides fun signOut(repo: AuthRepository) = SignOutUseCase(repo)
    @Provides fun createGroup(repo: GroupRepository) = CreateGroupUseCase(repo)
    @Provides fun joinGroup(repo: GroupRepository) = JoinGroupUseCase(repo)
    @Provides fun deleteGroup(repo: GroupRepository) = DeleteGroupUseCase(repo)
    @Provides fun createDraft(repo: RequestRepository) = CreateDraftUseCase(repo)
    @Provides fun saveDraft(repo: RequestRepository) = SaveDraftUseCase(repo)
    @Provides fun submitRequest(repo: RequestRepository) = SubmitRequestUseCase(repo)
    @Provides fun changeStatus(repo: RequestRepository) = UpdateRequestStatusUseCase(repo)
    @Provides fun requestModifications(repo: RequestRepository) = RequestModificationsUseCase(repo)
    @Provides fun deleteDraft(repo: RequestRepository) = DeleteDraftUseCase(repo)
    @Provides fun exportExcel(repo: ExportRepository) = ExportRequestsToExcelUseCase(repo)
    @Provides fun observeInventory(repo: InventoryRepository) = ObserveGroupInventoryUseCase(repo)
    @Provides fun adjustInventoryQuantity(repo: InventoryRepository) = AdjustInventoryQuantityUseCase(repo)
    @Provides fun addCustomInventoryItem(repo: InventoryRepository) = AddCustomInventoryItemUseCase(repo)
    @Provides fun observeAssetSections(repo: AssetRepository) = ObserveAssetSectionsUseCase(repo)
    @Provides fun observeAssetLines(repo: AssetRepository) = ObserveAssetLinesUseCase(repo)
    @Provides fun observeLineMachines(repo: AssetRepository) = ObserveLineMachinesUseCase(repo)
    @Provides fun initializeSharedAssetDirectory(repo: AssetRepository) = InitializeSharedAssetDirectoryUseCase(repo)
    @Provides fun createAssetLine(repo: AssetRepository) = CreateAssetLineUseCase(repo)
    @Provides fun saveMachineAsset(repo: AssetRepository) = SaveMachineAssetUseCase(repo)
    @Provides fun deleteMachineAsset(repo: AssetRepository) = DeleteMachineAssetUseCase(repo)
}
