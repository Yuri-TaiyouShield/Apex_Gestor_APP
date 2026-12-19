package DTO;

import jakarta.validation.constraints.NotNull;

public record TrocarFilialRequestDTO(@NotNull Long filialId) {
}
