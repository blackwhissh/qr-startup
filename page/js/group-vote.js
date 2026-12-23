(function () {
  var key = "qr-group-voter";
  var field = document.getElementById("group-voter");
  if (!field) return;
  var voter = "";
  try {
    voter = localStorage.getItem(key) || "";
    if (!voter) {
      voter = Math.random().toString(16).slice(2) + Date.now().toString(16);
      localStorage.setItem(key, voter);
    }
  } catch (error) {
    voter = "local-" + Date.now().toString(16);
  }
  field.value = voter;
})();
