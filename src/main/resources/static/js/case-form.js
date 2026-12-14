// 從瀏覽器「上一頁」回到這個表單時，有些瀏覽器會直接顯示記憶體裡的舊畫面（往返快取），
// 不會重新向伺服器要資料。偵測到這種情況就重新載入，讓伺服器判斷案件目前的狀態
// （例如已結案，就會導回案件頁）。
window.addEventListener('pageshow', function (event) {
  if (event.persisted) {
    window.location.reload();
  }
});

// 依驗證方式切換欄位：憑證驗證不需要電信商與裝置資訊
(function () {
  var method = document.getElementById('method');
  var fields = document.getElementById('mobileFields');
  function refresh() {
    var mobile = method.value === 'MOBILE_ID';
    fields.disabled = !mobile;
    fields.classList.toggle('off', !mobile);
    document.getElementById('certNote').hidden = mobile;
  }
  method.addEventListener('change', refresh);
  refresh();
})();
