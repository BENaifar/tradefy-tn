package tn.esprit.pi5eme.controller.trading;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.dto.PageResponse;
import tn.esprit.pi5eme.dto.trading.TradingDtos.*;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.trading.TradingService;

@RestController @RequestMapping("/api/trading/admin") @RequiredArgsConstructor
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class TradingAdminController {
    private final TradingService trading;
    @PatchMapping("/execution")
    public ApiResponse<SimulationStatus> execution(@AuthenticationPrincipal UserDetailsImpl p,@RequestBody PauseRequest r) {
        return ApiResponse.success("Execution setting recorded",trading.pause(p.getId(),r.paused()));
    }
    @GetMapping("/orders")
    public ApiResponse<PageResponse<OrderView>> orders(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size) {
        return ApiResponse.success("All simulation orders",trading.list(null,null,null,null,null,null,page,size));
    }
}
