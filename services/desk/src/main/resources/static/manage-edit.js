const form = document.querySelector("form.editor");

document.addEventListener("click", (event) => {
  const add = event.target.closest("[data-add]");
  if (add) {
    if (add.dataset.add === "dish") {
      const items = add.parentElement.querySelector(".items");
      if (items) items.append(clone("dish-template"));
    } else {
      const host = document.getElementById(add.dataset.add);
      if (host) host.append(clone(add.dataset.template));
    }
    reindex();
    return;
  }
  const remove = event.target.closest("[data-remove]");
  if (!remove) return;
  const row = remove.closest(remove.dataset.remove);
  if (row) row.remove();
  reindex();
});

if (form) form.addEventListener("submit", () => reindex());
if (form) form.addEventListener("input", renderPreview);
reindex();
renderPreview();

function renderPreview() {
  const host = document.getElementById("menu-preview");
  if (!host || !form) return;
  host.replaceChildren();
  const heading = document.createElement("h2");
  heading.textContent = "Preview";
  host.append(heading);
  form.querySelectorAll("#menu-groups .group").forEach((group) => {
    const title = document.createElement("h3");
    title.textContent = group.querySelector("[data-name='groupTitle']")?.value || "Menu";
    host.append(title);
    group.querySelectorAll(".item").forEach((item) => {
      const name = item.querySelector("[data-name='itemName']")?.value || "";
      const price = item.querySelector("[data-name='itemPrice']")?.value || "";
      if (!name && !price) return;
      const row = document.createElement("p");
      row.className = "preview-row";
      const left = document.createElement("span");
      left.textContent = name;
      const right = document.createElement("b");
      right.textContent = price;
      row.append(left, right);
      host.append(row);
    });
  });
}

function clone(id) {
  const template = document.getElementById(id);
  return template ? template.content.cloneNode(true) : document.createDocumentFragment();
}

function reindex() {
  document.querySelectorAll("#hour-rows .hour").forEach((row, index) => {
    row.querySelectorAll("[data-name]").forEach((input) => {
      const key = input.dataset.name;
      input.name = key.includes("$") ? key.replaceAll("$", String(index)) : key;
    });
  });
  document.querySelectorAll("#menu-links .menu-link, #social-links .social").forEach((row) => {
    row.querySelectorAll("[data-name]").forEach((input) => {
      input.name = input.dataset.name;
    });
  });
  document.querySelectorAll("#menu-groups .group").forEach((group, index) => {
    group.querySelectorAll("[data-name]").forEach((input) => {
      if (input.closest(".item")) return;
      input.name = input.dataset.name;
    });
    group.querySelectorAll(".item").forEach((item) => {
      item.querySelectorAll("[data-name]").forEach((input) => {
        input.name = input.dataset.name + index;
      });
    });
  });
}
