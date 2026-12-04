package Service;

import Model.Menu;
import Repository.MenuRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class MenuService {

    private final MenuRepository menuRepository;
    private final AuditTrailService auditTrailService;

    @Autowired
    public MenuService(MenuRepository menuRepository, AuditTrailService auditTrailService) {
        this.menuRepository = menuRepository;
        this.auditTrailService = auditTrailService;
    }

    public List<Menu> listarTodos() {
        return menuRepository.findAll();
    }

    public Optional<Menu> buscarPorId(Long id) {
        return menuRepository.findById(id);
    }

    public Menu salvar(Menu menu) {
        Menu salvo = menuRepository.save(menu);
        auditTrailService.registrarSistema("MENU_SALVO", "Menu", salvo.getIdMenu(), null, resumoMenu(salvo));
        return salvo;
    }

    public Menu desativar(Long id) {
        Menu menu = menuRepository.findById(id).orElseThrow(() -> new EntityNotFoundException("Menu nao encontrado"));
        String anterior = resumoMenu(menu);
        menu.setExibir(0);
        Menu salvo = menuRepository.save(menu);
        auditTrailService.registrarSistema("MENU_DESATIVADO", "Menu", salvo.getIdMenu(), anterior, resumoMenu(salvo));
        return salvo;
    }

    private String resumoMenu(Menu menu) {
        return "nome=" + menu.getNome() + ";link=" + menu.getLink() + ";exibir=" + menu.getExibir();
    }
}
