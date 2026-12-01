export function validateProject(name: string, description: string) {
  const nameLength = Array.from(name.trim()).length
  return {
    name: !nameLength
      ? 'Укажите название проекта, чтобы продолжить.'
      : nameLength > 120
        ? 'Название может содержать до 120 символов.'
        : '',
    description:
      Array.from(description.trim()).length > 2000
        ? 'Описание может содержать до 2000 символов.'
        : '',
  }
}
