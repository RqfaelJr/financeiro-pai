package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.response.RadarResponse;
import junior.rafael.financeiro.service.RadarService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/painel")
@RequiredArgsConstructor
public class PainelController {

    private final RadarService radarService;

    /** Radar M/M+1/M+2; sem data, o mês de hoje. */
    @GetMapping("/radar")
    public RadarResponse radar(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return radarService.radar(data == null ? LocalDate.now() : data);
    }
}
