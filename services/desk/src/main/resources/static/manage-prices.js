const form = document.querySelector("form.price-editor");
if (form) {
  form.addEventListener("input", (event) => {
    const input = event.target.closest("input[name^='itemPrice']");
    if (!input) return;
    const preview = input.closest("label")?.nextElementSibling?.querySelector("[data-preview-price]");
    if (preview) preview.textContent = input.value;
  });
}
